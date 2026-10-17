package com.joylink.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.account.dto.AddressRequest;
import com.joylink.account.dto.ChangePasswordRequest;
import com.joylink.account.dto.RegisterRequest;
import com.joylink.account.entity.Account;
import com.joylink.account.entity.Address;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.mapper.AddressMapper;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.account.service.AccountService;
import com.joylink.account.service.AddressService;
import com.joylink.shared.audit.OperationLog;
import com.joylink.shared.audit.OperationLogMapper;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import com.joylink.shared.config.MockMvcContextConfiguration;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import jakarta.servlet.http.Cookie;
import jakarta.validation.ConstraintViolationException;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "JOYLINK_PERSISTENCE_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_persistence_test")
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=${JOYLINK_PERSISTENCE_TEST_DB_URL}?connectionTimeZone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}",
        "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(MockMvcContextConfiguration.class)
class AddressIntegrationTests {
    private static final String BASE = "/api/account/addresses";
    private static final String PASSWORD = "Address_Test9!";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AddressService service;
    @Autowired AccountService accountService;
    @Autowired AddressMapper addresses;
    @Autowired AccountMapper accounts;
    @Autowired OperationLogMapper logs;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void customerMaintainsMultipleAddressesAndAppendsPrivateMetadataOnly() throws Exception {
        var customer = customer();
        var session = login(customer);
        mvc.perform(get(BASE).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        var input = body();
        input.put("customerId", "1");
        input.put("id", "1");
        var first = data(write(post(BASE).session(session), input).andExpect(status().isCreated()).andReturn());
        long firstId = first.get("id").asLong();
        assertThat(first.get("id").isTextual()).isTrue();
        assertThat(first.properties()).hasSize(5);
        assertThat(first.get("isDefault").asBoolean()).isFalse();
        assertThat(addresses.selectById(firstId).getCustomerId()).isEqualTo(customer.getId());
        var second = create(session);
        mvc.perform(get(BASE).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(first.get("id").asText()))
                .andExpect(jsonPath("$.data[1].id").value(Long.toString(second)));
        var changed = body();
        changed.put("recipientName", "其他收件人");
        changed.put("addressText", "新的完整地址");
        write(put(BASE + "/" + firstId).session(session), changed).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recipientName").value("其他收件人"));
        mvc.perform(get(BASE + "/" + firstId).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.addressText").value("新的完整地址"));
        write(delete(BASE + "/" + firstId).session(session), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get(BASE + "/" + firstId).session(session)).andExpect(status().isNotFound());
        mvc.perform(get(BASE).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(Long.toString(second)));
        var recorded = logs.selectList(Wrappers.<OperationLog>lambdaQuery()
                .eq(OperationLog::getActorId, customer.getId()).orderByAsc(OperationLog::getId));
        assertThat(recorded).extracting(OperationLog::getAction).containsExactly(
                OperationAction.ADDRESS_CREATED, OperationAction.ADDRESS_CREATED,
                OperationAction.ADDRESS_UPDATED, OperationAction.ADDRESS_DELETED);
        assertThat(recorded).allSatisfy(log -> {
            assertThat(log.getActorKind()).isEqualTo(ActorKind.CUSTOMER);
            assertThat(log.getEntityType()).isEqualTo(EntityType.ADDRESS);
            assertThat(log.getSource()).isEqualTo(OperationSource.REQUEST);
            assertThat(log.getResult()).isEqualTo(OperationResult.SUCCESS);
            assertThat(log.getDetail()).isNull();
            assertThat(log.getOccurredAt()).isNotNull();
            assertThat(log.getRecordedAt()).isNotNull();
        });
        assertThat(recorded.get(3).getEntityId()).isEqualTo(firstId);
    }

    @Test
    void createAndUpdateAcceptMinimumAndMaximumFieldLengths() throws Exception {
        var session = login(customer());
        for (var input : List.of(Map.of("recipientName", "甲", "phone", "01234567890", "addressText", "家"),
                Map.of("recipientName", "收".repeat(30), "phone", "99999999999", "addressText", "址".repeat(200)))) {
            var created = data(write(post(BASE).session(session), input)
                    .andExpect(status().isCreated()).andReturn());
            write(put(BASE + "/" + created.get("id").asText()).session(session), input)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.recipientName").value(input.get("recipientName")))
                    .andExpect(jsonPath("$.data.addressText").value(input.get("addressText")));
        }
    }

    @Test
    void invalidCreateAndUpdateReportFieldsAndLeaveAddressesAndLogsUnchanged() throws Exception {
        var customer = customer();
        var session = login(customer);
        long addressId = create(session);
        var invalid = List.of(Map.entry("recipientName", ""), Map.entry("recipientName", " "),
                Map.entry("recipientName", "收".repeat(31)), Map.entry("phone", "1234567890"),
                Map.entry("phone", "123456789012"), Map.entry("phone", "1234567890a"),
                Map.entry("addressText", ""), Map.entry("addressText", " "),
                Map.entry("addressText", "址".repeat(201)));
        for (var field : invalid) {
            var input = body();
            input.put(field.getKey(), field.getValue());
            assertInvalidBoth(session, addressId, input, field.getKey());
        }
        for (String field : List.of("recipientName", "phone", "addressText")) {
            var input = body();
            input.remove(field);
            assertInvalidBoth(session, addressId, input, field);
            input.put(field, null);
            assertInvalidBoth(session, addressId, input, field);
        }
        assertThat(addressCount(customer.getId())).isEqualTo(1);
        assertThat(logCount(customer.getId())).isEqualTo(1);
        assertThat(addresses.selectById(addressId).getAddressText()).isEqualTo(body().get("addressText"));
    }

    @Test
    void anonymousRequestsAndMissingCsrfCannotAccessOrChangeAddresses() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        write(post(BASE), body()).andExpect(status().isUnauthorized());
        var customer = customer();
        mvc.perform(post(BASE).session(login(customer)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(body())))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
        assertThat(addressCount(customer.getId())).isZero();
        assertThat(logCount(customer.getId())).isZero();
    }

    @Test
    void anotherCustomerCannotReadUpdateOrDeleteAnAddress() throws Exception {
        var owner = customer();
        long addressId = create(login(owner));
        var other = customer();
        var session = login(other);
        mvc.perform(get(BASE).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get(BASE + "/" + addressId).session(session)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        write(put(BASE + "/" + addressId).session(session), body()).andExpect(status().isNotFound());
        write(delete(BASE + "/" + addressId).session(session), null).andExpect(status().isNotFound());
        assertThat(addresses.selectById(addressId).getCustomerId()).isEqualTo(owner.getId());
        assertThat(logCount(owner.getId())).isEqualTo(1);
        assertThat(logCount(other.getId())).isZero();
    }

    @Test
    void administratorCannotAccessAddressBookThroughHttpOrService() throws Exception {
        var owner = customer();
        long addressId = create(login(owner));
        var admin = customer();
        accounts.update(Wrappers.<Account>lambdaUpdate().eq(Account::getId, admin.getId())
                .set(Account::getRole, AccountRole.ADMIN));
        admin.setRole(AccountRole.ADMIN);
        try {
            var session = login(admin);
            mvc.perform(get(BASE).session(session)).andExpect(status().isForbidden());
            mvc.perform(get(BASE + "/" + addressId).session(session)).andExpect(status().isForbidden());
            write(post(BASE).session(session), body()).andExpect(status().isForbidden());
            write(put(BASE + "/" + addressId).session(session), body()).andExpect(status().isForbidden());
            write(delete(BASE + "/" + addressId).session(session), null).andExpect(status().isForbidden());
            assertThatThrownBy(() -> as(admin, () -> service.list(owner.getId())))
                    .isInstanceOf(AccessDeniedException.class);
            assertThat(addresses.selectById(addressId)).isNotNull();
            assertThat(logCount(admin.getId())).isZero();
        } finally {
            accounts.update(Wrappers.<Account>lambdaUpdate().eq(Account::getId, admin.getId())
                    .set(Account::getRole, AccountRole.CUSTOMER));
        }
    }

    @Test
    void passwordChangeRejectsOldSessionsAndStaleServiceWrites() throws Exception {
        var customer = customer();
        var session = login(customer);
        long id = create(session);
        accountService.changePassword(customer.getId(), 0, passwordChange());
        mvc.perform(get(BASE).session(session)).andExpect(status().isUnauthorized());
        assertThat(session.isInvalid()).isTrue();
        assertAuthRequired(() -> as(customer, () -> service.create(customer.getId(), 0, input())));
        assertAuthRequired(() -> as(customer, () -> service.update(customer.getId(), 0, id, input())));
        assertAuthRequired(() -> as(customer, () -> {
            service.delete(customer.getId(), 0, id);
            return null;
        }));
        assertThat(addressCount(customer.getId())).isEqualTo(1);
        assertThat(logCount(customer.getId())).isEqualTo(1);
    }

    @Test
    void addressWriteWaitingForPasswordChangeChecksVersionAfterObtainingAccountLock() throws Exception {
        var customer = customer();
        var changed = new CountDownLatch(1);
        var allowCommit = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var password = executor.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
                accountService.changePassword(customer.getId(), 0, passwordChange());
                changed.countDown();
                try {
                    if (!allowCommit.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Password test timeout");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
            }));
            assertThat(changed.await(10, TimeUnit.SECONDS)).isTrue();
            var address = executor.submit(() -> as(customer, () -> {
                try {
                    service.create(customer.getId(), 0, input());
                    return null;
                } catch (BusinessException ex) {
                    return ex.getCode();
                }
            }));
            long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            boolean waiting = false;
            while (System.nanoTime() < deadline) {
                if (jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits", Integer.class) > 0) {
                    waiting = true;
                    break;
                }
                Thread.sleep(20);
            }
            assertThat(waiting).as("address write waits for the account row lock").isTrue();
            allowCommit.countDown();
            password.get(10, TimeUnit.SECONDS);
            assertThat(address.get(10, TimeUnit.SECONDS)).isEqualTo(ErrorCode.AUTHENTICATION_REQUIRED);
            assertThat(addressCount(customer.getId())).isZero();
            assertThat(logCount(customer.getId())).isZero();
        } finally {
            allowCommit.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void auditDatabaseFailureRollsBackCreateUpdateAndDelete() throws Exception {
        var customer = customer();
        var session = login(customer);
        long addressId = create(session);
        jdbc.execute("CREATE TRIGGER address_test_reject_log BEFORE INSERT ON operation_log FOR EACH ROW "
                + "BEGIN IF NEW.actor_id = " + customer.getId()
                + " THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Simulated address audit failure'; END IF; END");
        try {
            write(post(BASE).session(session), body()).andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
            var update = body();
            update.put("addressText", "不应保存的更新地址");
            write(put(BASE + "/" + addressId).session(session), update).andExpect(status().isInternalServerError());
            assertThat(addresses.selectById(addressId).getAddressText()).isEqualTo(body().get("addressText"));
            write(delete(BASE + "/" + addressId).session(session), null).andExpect(status().isInternalServerError());
            assertThat(addresses.selectById(addressId)).isNotNull();
            assertThat(addressCount(customer.getId())).isEqualTo(1);
            assertThat(logCount(customer.getId())).isEqualTo(1);
        } finally {
            jdbc.execute("DROP TRIGGER address_test_reject_log");
        }
    }

    @Test
    void enclosingTransactionRollbackRemovesAddressAndSuccessfulAuditTogether() throws Exception {
        var customer = customer();
        assertThatThrownBy(() -> as(customer, () -> {
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                service.create(customer.getId(), 0, input());
                throw new IllegalStateException("Simulated transaction failure");
            });
            return null;
        })).isInstanceOf(IllegalStateException.class);
        assertThat(addressCount(customer.getId())).isZero();
        assertThat(logCount(customer.getId())).isZero();
    }

    @Test
    void serviceValidatesAddressFieldsOutsideHttp() throws Exception {
        var customer = customer();
        var invalid = input();
        invalid.setPhone("invalid");
        assertThatThrownBy(() -> as(customer, () -> service.create(customer.getId(), 0, invalid)))
                .isInstanceOf(ConstraintViolationException.class);
        assertThat(addressCount(customer.getId())).isZero();
        assertThat(logCount(customer.getId())).isZero();
    }

    private void assertInvalidBoth(MockHttpSession session, long id, Object input, String field) throws Exception {
        write(post(BASE).session(session), input).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(org.hamcrest.Matchers.hasItem(field)));
        write(put(BASE + "/" + id).session(session), input).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(org.hamcrest.Matchers.hasItem(field)));
    }

    @Test
    void defaultAddressCanBeSwitchedClearedAndDeletedWithoutChangingOtherAddresses() throws Exception {
        var owner = customer();
        var session = login(owner);
        var input = body();
        input.put("isDefault", true);
        long first = data(write(post(BASE).session(session), input).andExpect(status().isCreated()).andReturn())
                .get("id").asLong();
        long second = create(session);
        write(put(BASE + "/" + second + "/default").session(session), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isDefault").value(true));
        long logsBeforeRepeat = logCount(owner.getId());
        write(put(BASE + "/" + second + "/default").session(session), null).andExpect(status().isOk());
        assertThat(logCount(owner.getId())).isEqualTo(logsBeforeRepeat);
        assertThat(addresses.selectById(first).getIsDefault()).isFalse();
        write(put(BASE + "/" + second).session(session), body()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isDefault").value(true));
        input.put("isDefault", false);
        write(put(BASE + "/" + second).session(session), input).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isDefault").value(false));
        write(put(BASE + "/" + first).session(session), Map.of("recipientName", "甲", "phone", "13800000001",
                "addressText", "默认地址", "isDefault", true)).andExpect(status().isOk());
        write(delete(BASE + "/" + first).session(session), null).andExpect(status().isOk());
        assertThat(addresses.selectById(second).getIsDefault()).isFalse();
    }

    @Test
    void concurrentDefaultChangesKeepOneDefaultAndRejectForeignOrStaleRequests() throws Exception {
        var owner = customer();
        var session = login(owner);
        long first = create(session), second = create(session);
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var one = pool.submit(() -> { start.await(); return as(owner, () -> service.setDefault(owner.getId(), 0, first)); });
            var two = pool.submit(() -> { start.await(); return as(owner, () -> service.setDefault(owner.getId(), 0, second)); });
            start.countDown();
            one.get(10, TimeUnit.SECONDS);
            two.get(10, TimeUnit.SECONDS);
            assertThat(addresses.selectCount(Wrappers.<Address>lambdaQuery()
                    .eq(Address::getCustomerId, owner.getId()).eq(Address::getIsDefault, true))).isEqualTo(1);
        } finally { pool.shutdownNow(); }
        var outsider = customer();
        write(put(BASE + "/" + first + "/default").session(login(outsider)), null).andExpect(status().isNotFound());
        mvc.perform(put(BASE + "/" + first + "/default").session(session)).andExpect(status().isForbidden());
        accountService.changePassword(owner.getId(), 0, passwordChange());
        assertAuthRequired(() -> as(owner, () -> service.setDefault(owner.getId(), 0, first)));
    }

    @Test
    void failedDefaultSwitchRollsBackPreviousDefaultAndDatabaseRejectsDuplicates() throws Exception {
        var owner = customer();
        var session = login(owner);
        long first = create(session), second = create(session);
        as(owner, () -> service.setDefault(owner.getId(), 0, first));
        assertThatThrownBy(() -> jdbc.update("UPDATE address SET is_default = TRUE WHERE id = ?", second))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        jdbc.execute("CREATE TRIGGER default_test_reject_log BEFORE INSERT ON operation_log FOR EACH ROW "
                + "BEGIN IF NEW.actor_id = " + owner.getId()
                + " THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Simulated default audit failure'; END IF; END");
        try {
            write(put(BASE + "/" + second + "/default").session(session), null).andExpect(status().isInternalServerError());
            assertThat(addresses.selectById(first).getIsDefault()).isTrue();
            assertThat(addresses.selectById(second).getIsDefault()).isFalse();
        } finally { jdbc.execute("DROP TRIGGER default_test_reject_log"); }
    }

    private Account customer() {
        var request = new RegisterRequest();
        request.setUsername("addr_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        request.setPassword(PASSWORD);
        request.setEmail("shared-address@example.invalid");
        return accounts.selectById(accountService.register(request).id());
    }

    private MockHttpSession login(Account customer) throws Exception {
        return (MockHttpSession) write(post("/api/auth/login"),
                Map.of("username", customer.getUsername(), "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private long create(MockHttpSession session) throws Exception {
        return data(write(post(BASE).session(session), body()).andExpect(status().isCreated()).andReturn())
                .get("id").asLong();
    }

    private HashMap<String, Object> body() {
        var body = new HashMap<String, Object>();
        body.put("recipientName", "地址收件人");
        body.put("phone", "13800138000");
        body.put("addressText", "南京市示例街道一号");
        return body;
    }

    private AddressRequest input() {
        var request = new AddressRequest();
        request.setRecipientName((String) body().get("recipientName"));
        request.setPhone((String) body().get("phone"));
        request.setAddressText((String) body().get("addressText"));
        return request;
    }

    private ChangePasswordRequest passwordChange() {
        var request = new ChangePasswordRequest();
        request.setCurrentPassword(PASSWORD);
        request.setNewPassword("Address_Changed9!");
        return request;
    }

    private long addressCount(long customerId) {
        return addresses.selectCount(Wrappers.<Address>lambdaQuery().eq(Address::getCustomerId, customerId));
    }

    private long logCount(long customerId) {
        return logs.selectCount(Wrappers.<OperationLog>lambdaQuery().eq(OperationLog::getActorId, customerId));
    }

    private JsonNode data(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray()).get("data");
    }

    private ResultActions write(MockHttpServletRequestBuilder request, Object body) throws Exception {
        Cookie csrf = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        request.cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        return mvc.perform(request);
    }

    private <T> T as(Account account, Callable<T> action) throws Exception {
        var previous = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        var principal = new AccountPrincipal(account);
        principal.eraseCredentials();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try {
            return action.call();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    private void assertAuthRequired(Callable<?> action) {
        assertThatThrownBy(action::call).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo(ErrorCode.AUTHENTICATION_REQUIRED));
    }
}
