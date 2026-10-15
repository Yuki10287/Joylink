package com.joylink.shared.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.account.AccountRole;
import com.joylink.account.entity.Account;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import jakarta.validation.ConstraintViolationException;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "JOYLINK_PERSISTENCE_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_persistence_test")
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=${JOYLINK_PERSISTENCE_TEST_DB_URL}?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&useAffectedRows=false&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}",
        "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
class OperationLogServiceIntegrationTests {
    @Autowired OperationLogService service;
    @Autowired OperationLogMapper logs;
    @Autowired AccountMapper accounts;
    @Autowired PlatformTransactionManager transactions;
    @Autowired ObjectMapper json;

    @Test
    void appendPreservesBusinessTimeAndGeneratesIndependentRecords() {
        var account = account();
        var entry = entry(account.getId());
        var tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> service.append(entry));
        var first = logs.selectOne(Wrappers.<OperationLog>lambdaQuery()
                .eq(OperationLog::getActorId, account.getId()));
        assertThat(first.getId()).isPositive();
        assertThat(first.getActorKind()).isEqualTo(ActorKind.CUSTOMER);
        assertThat(first.getSource()).isEqualTo(OperationSource.REQUEST);
        assertThat(first.getAction()).isEqualTo(OperationAction.ADDRESS_CREATED);
        assertThat(first.getEntityType()).isEqualTo(EntityType.ADDRESS);
        assertThat(first.getEntityId()).isEqualTo(account.getId());
        assertThat(first.getResult()).isEqualTo(OperationResult.SUCCESS);
        assertThat(first.getDetail()).isNull();
        assertThat(first.getOccurredAt()).isEqualTo(entry.occurredAt());
        assertThat(first.getRecordedAt()).isAfter(entry.occurredAt());

        tx.executeWithoutResult(status -> service.append(entry));
        var records = logs.selectList(Wrappers.<OperationLog>lambdaQuery()
                .eq(OperationLog::getActorId, account.getId()).orderByAsc(OperationLog::getId));
        assertThat(records).hasSize(2);
        assertThat(records.get(1).getId()).isGreaterThan(first.getId());
        assertThat(records.get(0).getRecordedAt()).isEqualTo(first.getRecordedAt());
    }

    @Test
    void appendRequiresTheCallingBusinessTransaction() {
        assertThatThrownBy(() -> service.append(entry(1L)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void invalidEntriesFailVisibly() {
        var tx = new TransactionTemplate(transactions);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> service.append(null)))
                .isInstanceOf(ConstraintViolationException.class);
        var missingActor = entry(null);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> service.append(missingActor)))
                .isInstanceOf(IllegalArgumentException.class);
        var arrayDetail = new OperationLogEntry(ActorKind.SYSTEM, null, OperationSource.SCHEDULER,
                OperationAction.GAME_STOCK_CHANGED, EntityType.GAME, 1L, OperationResult.SUCCESS,
                json.createArrayNode(), LocalDateTime.of(2020, 1, 1, 0, 0));
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> service.append(arrayDetail)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void orderEventKeepsInitialNullStateAndRequiresTransitionDetails() {
        var detail = json.createObjectNode().putNull("from_status")
                .put("to_status", "PENDING_PAYMENT").put("reason", "创建订单");
        var entry = new OperationLogEntry(ActorKind.SYSTEM, null, OperationSource.SCHEDULER,
                OperationAction.ORDER_STATE_CHANGED, EntityType.ORDER, 1L, OperationResult.SUCCESS,
                detail, LocalDateTime.of(2020, 1, 1, 0, 0));
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            service.append(entry);
            var record = logs.selectOne(Wrappers.<OperationLog>lambdaQuery()
                    .eq(OperationLog::getAction, OperationAction.ORDER_STATE_CHANGED)
                    .orderByDesc(OperationLog::getId).last("LIMIT 1"));
            assertThat(record.getDetail()).isEqualTo(detail);
            status.setRollbackOnly();
        });
        detail.remove("reason");
        assertThatThrownBy(() -> new TransactionTemplate(transactions)
                .executeWithoutResult(status -> service.append(entry)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void outerFailureRollsBackAnAlreadyWrittenLog() {
        var account = account();
        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            service.append(entry(account.getId()));
            throw new IllegalStateException("模拟业务事务失败");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(logs.selectCount(Wrappers.<OperationLog>lambdaQuery()
                .eq(OperationLog::getActorId, account.getId()))).isZero();
    }

    @Test
    void logInsertionFailureRollsBackBusinessUpdate() {
        var account = account();
        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            accounts.update(Wrappers.<Account>lambdaUpdate().eq(Account::getId, account.getId())
                    .set(Account::getNickname, "本次修改应回滚"));
            service.append(entry(Long.MAX_VALUE));
        })).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(accounts.selectById(account.getId()).getNickname()).isEqualTo("日志测试账户");
    }

    private OperationLogEntry entry(Long actorId) {
        return new OperationLogEntry(ActorKind.CUSTOMER, actorId, OperationSource.REQUEST,
                OperationAction.ADDRESS_CREATED, EntityType.ADDRESS, actorId, OperationResult.SUCCESS,
                null, LocalDateTime.of(2020, 1, 1, 0, 0));
    }

    private Account account() {
        var account = new Account();
        account.setUsername("audit_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        account.setPasswordHash("unused-test-hash");
        account.setNickname("日志测试账户");
        account.setEmail("audit@example.invalid");
        account.setRole(AccountRole.CUSTOMER);
        accounts.insert(account);
        return account;
    }
}
