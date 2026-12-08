package com.joylink.shared.audit;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.web.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class DefaultOperationLogService implements OperationLogService {
    private final OperationLogMapper logs;

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public PageResult<OperationLogView> list(OperationLogQuery query) {
        return list(query, OperationLogScope.ALL);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public PageResult<OperationLogView> list(OperationLogQuery query, OperationLogScope scope) {
        var filter = Wrappers.<OperationLog>lambdaQuery()
                .notIn(!scope.excludedActions().isEmpty(), OperationLog::getAction, scope.excludedActions())
                .eq(scope.actorKind() != null, OperationLog::getActorKind, scope.actorKind())
                .eq(scope.actorId() != null, OperationLog::getActorId, scope.actorId())
                .ge(scope.from() != null, OperationLog::getOccurredAt, scope.from())
                .lt(scope.before() != null, OperationLog::getOccurredAt, scope.before())
                .eq(query.getAction() != null, OperationLog::getAction, query.getAction())
                .eq(query.getEntityType() != null, OperationLog::getEntityType, query.getEntityType())
                .eq(query.getEntityId() != null, OperationLog::getEntityId, query.getEntityId())
                .eq(query.getResult() != null, OperationLog::getResult, query.getResult())
                .orderByDesc(scope.chronological(), OperationLog::getOccurredAt)
                .orderByDesc(OperationLog::getId);
        return PageResult.from(logs.selectPage(new Page<>(query.getPage(), query.getPageSize()), filter),
                OperationLogView::from);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(OperationLogEntry entry) {
        boolean accountActor = entry.actorKind() == ActorKind.CUSTOMER || entry.actorKind() == ActorKind.ADMIN;
        Assert.isTrue(accountActor == (entry.actorId() != null), "账户操作者必须提供编号，系统或匿名操作者不提供编号");
        Assert.isTrue(entry.detail() == null || entry.detail().isObject(), "操作详情必须为 JSON 对象");
        if (entry.action() == OperationAction.ORDER_STATE_CHANGED) {
            var detail = entry.detail();
            Assert.isTrue(entry.entityType() == EntityType.ORDER && entry.entityId() != null
                    && entry.result() == OperationResult.SUCCESS && detail != null
                    && detail.has("from_status") && detail.hasNonNull("to_status")
                    && detail.path("reason").isTextual() && !detail.path("reason").asText().isBlank(),
                    "订单状态记录必须包含订单编号、原状态、新状态和原因，并表示成功结果");
        }

        var log = new OperationLog();
        log.setActorKind(entry.actorKind());
        log.setActorId(entry.actorId());
        log.setSource(entry.source());
        log.setAction(entry.action());
        log.setEntityType(entry.entityType());
        log.setEntityId(entry.entityId());
        log.setResult(entry.result());
        log.setDetail(entry.detail());
        log.setOccurredAt(entry.occurredAt());
        logs.insert(log);
    }
}
