package com.joylink.notification;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.account.AccountRole;
import com.joylink.account.entity.Account;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.notification.dto.MailAttemptQuery;
import com.joylink.notification.dto.MailAttemptView;
import com.joylink.notification.entity.MailAttempt;
import com.joylink.notification.mapper.MailAttemptMapper;
import com.joylink.notification.mapper.ShipmentNoticeMapper;
import com.joylink.notification.service.ShipmentNoticeService;
import com.joylink.notification.enums.MailAttemptState;
import com.joylink.order.entity.CheckoutConfirmation;
import com.joylink.order.entity.CheckoutRequestContent;
import com.joylink.order.entity.RentalOrder;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.enums.PaymentResult;
import com.joylink.order.mapper.CheckoutConfirmationMapper;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.config.MockMvcContextConfiguration;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "JOYLINK_PERSISTENCE_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_persistence_test")
@SpringBootTest(properties = {
        "spring.config.import=", "joylink.order.expiry-cron=-", "joylink.order.receipt-cron=-",
        "spring.datasource.url=${JOYLINK_PERSISTENCE_TEST_DB_URL}?connectionTimeZone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}", "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(MockMvcContextConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ShipmentNoticeIntegrationTests {
    private static final LocalMailApiServer SERVER = new LocalMailApiServer();
    @DynamicPropertySource static void mailProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.config.import", () -> "");
        properties.add("joylink.mail.api-base", SERVER::baseUrl);
        properties.add("joylink.mail.api-key", () -> "local-test-key");
        properties.add("joylink.mail.read-timeout", () -> "2s");
    }
    @AfterAll static void closeServer() { SERVER.close(); }

    @Autowired ShipmentNoticeService service;
    @Autowired ShipmentNoticeMapper notices;
    @Autowired MailAttemptMapper attempts;
    @Autowired AccountMapper accounts;
    @Autowired CheckoutConfirmationMapper confirmations;
    @Autowired RentalOrderMapper orders;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoSpyBean OperationLogService logs;
    private Account admin;

    @BeforeEach void setup() {
        SERVER.reset();
        admin = account(AccountRole.ADMIN);
    }
    @AfterEach void clearSecurity() {
        jdbc.update("UPDATE account SET role = 'CUSTOMER' WHERE id = ?", admin.getId());
        SecurityContextHolder.clearContext();
    }

    @Test void registrationJoinsCallerTransactionAndNeverCallsHttpBeforeCommit() {
        var order = order();
        assertThatThrownBy(() -> register(order)).isInstanceOf(IllegalTransactionStateException.class);
        var transaction = new TransactionTemplate(transactions);
        assertThatThrownBy(() -> transaction.execute(status -> {
            register(order);
            assertThat(SERVER.requests()).isEmpty();
            throw new IllegalStateException("rollback fixture");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(notices.selectById(order.getId())).isNull();
        assertThat(count(order.getId())).isZero();
        long id = transaction.execute(status -> register(order));
        assertThat(attempts.selectById(id).getState()).isEqualTo(MailAttemptState.PENDING);
        assertThatThrownBy(() -> transaction.execute(status -> { service.submitInitial(id); return null; }))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(SERVER.requests()).isEmpty();
    }

    @Test void firstSubmissionPreservesFrozenContentAndDoesNotTreatQueuedAsDelivered() throws Exception {
        var order = order();
        long id = registered(order);
        service.submitInitial(id);
        service.submitInitial(id);
        var notice = notices.selectById(order.getId());
        var saved = attempts.selectById(id);
        assertThat(saved.getState()).isEqualTo(MailAttemptState.QUEUED);
        assertThat(saved.getPlatformMessageId()).isEqualTo("mail-" + saved.getRequestKey());
        assertThat(saved.getFailureReason()).isNull();
        assertThat(SERVER.requests()).singleElement().satisfies(request -> {
            assertThat(request.requestKey()).isEqualTo(saved.getRequestKey());
            assertThat(request.body().path("to").asText()).isEqualTo(notice.getRecipientEmail());
            assertThat(request.body().path("subject").asText()).isEqualTo(notice.getSubject());
            assertThat(request.body().path("text").asText()).isEqualTo(notice.getBody());
        });
        assertThat(asAdmin(() -> service.get(order.getId())).latestAttempt().state()).isEqualTo(MailAttemptState.QUEUED);
        assertThat(logCount(order.getId())).isEqualTo(1);
        String detail = jdbc.queryForObject("SELECT detail FROM operation_log WHERE entity_type = 'SHIPMENT_NOTICE' AND entity_id = ?", String.class, order.getId());
        assertThat(detail).contains("QUEUED", "started_at", "ended_at").doesNotContain("local-test-key", "@example.invalid", notice.getBody());
        var fields = json.readTree(detail);
        assertThat(fields.path("attempt_id").isTextual()).isTrue();
        assertThat(fields.path("attempt_id").asText()).isEqualTo(Long.toString(id));
        assertThat(fields.path("started_at").asText()).matches(".*T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,6})?");
        assertThat(fields.path("ended_at").asText()).matches(".*T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,6})?");
        assertOrderUnchanged(order);
    }

    @ParameterizedTest
    @EnumSource(value = MailAttemptState.class, names = {"SUBMITTED", "FAILED", "CANCELLED", "UNKNOWN"})
    void administratorQueryUpdatesActualResultAndKeepsFinishedResults(MailAttemptState state) throws Exception {
        var order = order();
        long id = registered(order);
        service.submitInitial(id);
        SERVER.enqueue(200, response(attempts.selectById(id).getPlatformMessageId(), state));
        var result = asAdmin(() -> service.verify(admin.getId(), order.getId(), id));
        assertThat(result.state()).isEqualTo(state);
        assertThat(SERVER.requests().get(1).method()).isEqualTo("GET");
        if (state != MailAttemptState.UNKNOWN) {
            assertThat(asAdmin(() -> service.verify(admin.getId(), order.getId(), id))).isEqualTo(result);
            assertThat(SERVER.requests()).hasSize(2);
        }
        assertOrderUnchanged(order);
    }

    @ParameterizedTest
    @EnumSource(value = MailAttemptState.class, names = {"PENDING", "QUEUED", "SUBMITTED", "UNKNOWN"})
    void retryRequiresAnExplicitFailureOrCancellation(MailAttemptState state) {
        var order = order();
        long id = registered(order);
        setState(id, state);
        assertCode(() -> asAdmin(() -> service.retry(admin.getId(), order.getId(), id)), ErrorCode.MAIL_STATE_CONFLICT);
        assertThat(count(order.getId())).isEqualTo(1);
        assertThat(SERVER.requests()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = MailAttemptState.class, names = {"FAILED", "CANCELLED"})
    void oneFailedRequestCanCreateOnlyOneSuccessorEvenIfThatSuccessorAlsoFails(MailAttemptState state) throws Exception {
        var order = order();
        long id = registered(order);
        setState(id, state);
        jdbc.update("UPDATE account SET email = 'changed@example.invalid' WHERE id = ?", order.getCustomerId());
        SERVER.enqueue(401, "{\"error_code\":\"invalid_api_key\"}");
        var executor = Executors.newFixedThreadPool(2);
        try {
            var a = executor.submit(() -> asAdmin(() -> service.retry(admin.getId(), order.getId(), id)));
            var b = executor.submit(() -> asAdmin(() -> service.retry(admin.getId(), order.getId(), id)));
            var first = a.get(10, TimeUnit.SECONDS);
            assertThat(b.get(10, TimeUnit.SECONDS)).isEqualTo(first);
            assertThat(first.state()).isEqualTo(MailAttemptState.FAILED);
            assertThat(asAdmin(() -> service.retry(admin.getId(), order.getId(), id))).isEqualTo(first);
            assertThat(count(order.getId())).isEqualTo(2);
            assertThat(SERVER.requests()).hasSize(1);
            assertThat(SERVER.requests().get(0).body().path("to").asText()).isEqualTo("frozen@example.invalid");
            assertThat(attempts.selectById(first.id()).getRequestKey()).isNotEqualTo(attempts.selectById(id).getRequestKey());
            var next = asAdmin(() -> service.retry(admin.getId(), order.getId(), first.id()));
            assertThat(next.state()).isEqualTo(MailAttemptState.QUEUED);
            assertThat(count(order.getId())).isEqualTo(3);
            assertThat(logCount(order.getId())).isEqualTo(4);
            String detail = jdbc.queryForObject("SELECT detail FROM operation_log WHERE entity_id = ? AND action = 'SHIPMENT_MAIL_RETRY' ORDER BY id LIMIT 1", String.class, order.getId());
            var fields = json.readTree(detail);
            assertThat(fields.path("failed_attempt_id").isTextual()).isTrue();
            assertThat(fields.path("attempt_id").isTextual()).isTrue();
        } finally { executor.shutdownNow(); }
        assertOrderUnchanged(order);
    }

    @Test void acceptedResponseLossIsVerifiedWithTheSameKeyAndCreatesNoExtraPlatformMail() throws Exception {
        var order = order();
        long id = registered(order);
        SERVER.enqueue(request -> { SERVER.accept(request); return null; });
        service.submitInitial(id);
        assertThat(attempts.selectById(id).getState()).isEqualTo(MailAttemptState.UNKNOWN);
        var result = asAdmin(() -> service.verify(admin.getId(), order.getId(), id));
        assertThat(result.state()).isEqualTo(MailAttemptState.QUEUED);
        assertThat(result.failureReason()).isNull();
        assertThat(SERVER.requests()).hasSize(2);
        assertThat(SERVER.requests().get(0).requestKey()).isEqualTo(SERVER.requests().get(1).requestKey());
        assertThat(SERVER.requests().get(0).body()).isEqualTo(SERVER.requests().get(1).body());
        assertThat(SERVER.acceptedCount()).isEqualTo(1);
        assertThat(count(order.getId())).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"401,invalid_api_key,FAILED", "429,daily_quota_exceeded,FAILED", "429,monthly_quota_exceeded,FAILED",
            "409,idempotency_conflict,UNKNOWN", "503,mail_unavailable,UNKNOWN"})
    void initialFailureAndUncertainAcceptanceHaveDifferentRetryEligibility(int status, String code, MailAttemptState state) {
        var order = order();
        long id = registered(order);
        SERVER.enqueue(status, "{\"error_code\":\"" + code + "\"}");
        service.submitInitial(id);
        assertThat(attempts.selectById(id).getState()).isEqualTo(state);
        assertThat(attempts.selectById(id).getFailureReason()).contains(code);
        assertThat(SERVER.requests()).hasSize(1);
        assertOrderUnchanged(order);
    }

    @Test void rejectedVerificationCannotTurnAnUncertainRequestIntoFailure() {
        var order = order();
        long id = registered(order);
        setState(id, MailAttemptState.UNKNOWN);
        var before = attempts.selectById(id);
        SERVER.enqueue(401, "{\"error_code\":\"invalid_api_key\",\"error\":\"private-response\"}");
        assertCode(() -> asAdmin(() -> service.verify(admin.getId(), order.getId(), id)), ErrorCode.MAIL_VERIFICATION_FAILED);
        var after = attempts.selectById(id);
        assertThat(after.getState()).isEqualTo(before.getState());
        assertThat(after.getUpdatedAt()).isEqualTo(before.getUpdatedAt());
        assertThat(after.getFailureReason()).isEqualTo(before.getFailureReason());
        assertCode(() -> asAdmin(() -> service.retry(admin.getId(), order.getId(), id)), ErrorCode.MAIL_STATE_CONFLICT);
        assertThat(logCount(order.getId())).isEqualTo(1);
    }

    @Test void queryErrorKeepsOriginalResultAndStillRecordsFailedCall() {
        var order = order();
        long id = registered(order);
        service.submitInitial(id);
        var before = attempts.selectById(id);
        SERVER.enqueue(503, "{\"error_code\":\"mail_unavailable\"}");
        assertCode(() -> asAdmin(() -> service.verify(admin.getId(), order.getId(), id)), ErrorCode.MAIL_VERIFICATION_FAILED);
        var after = attempts.selectById(id);
        assertThat(after.getState()).isEqualTo(MailAttemptState.QUEUED);
        assertThat(after.getUpdatedAt()).isEqualTo(before.getUpdatedAt());
        assertThat(after.getPlatformMessageId()).isEqualTo(before.getPlatformMessageId());
        assertThat(logCount(order.getId())).isEqualTo(2);
    }

    @Test void resultAndCallLogRollBackTogetherAndOriginalRequestRemainsVerifiable() throws Exception {
        var order = order();
        long id = registered(order);
        OperationLogService target = AopTestUtils.getUltimateTargetObject(logs);
        doThrow(new IllegalStateException("Injected audit write failure")).doCallRealMethod().when(target).append(any());
        assertThatThrownBy(() -> service.submitInitial(id)).isInstanceOf(IllegalStateException.class);
        assertThat(attempts.selectById(id).getState()).isEqualTo(MailAttemptState.PENDING);
        assertThat(attempts.selectById(id).getPlatformMessageId()).isNull();
        assertThat(logCount(order.getId())).isZero();
        assertThat(asAdmin(() -> service.verify(admin.getId(), order.getId(), id)).state()).isEqualTo(MailAttemptState.QUEUED);
        assertThat(count(order.getId())).isEqualTo(1);
        assertThat(SERVER.acceptedCount()).isEqualTo(1);
        assertThat(logCount(order.getId())).isEqualTo(1);
    }

    @Test void retryRegistrationAndItsLogRollBackBeforeAnySubmission() {
        var order = order();
        long id = registered(order);
        setState(id, MailAttemptState.FAILED);
        OperationLogService target = AopTestUtils.getUltimateTargetObject(logs);
        doThrow(new IllegalStateException("Injected retry-log failure")).when(target).append(any());
        assertThatThrownBy(() -> asAdmin(() -> service.retry(admin.getId(), order.getId(), id)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(count(order.getId())).isEqualTo(1);
        assertThat(SERVER.requests()).isEmpty();
    }

    @Test void waitingForHttpHoldsNoDatabaseTransactionOrRowLockAndSerializesMailCalls() throws Exception {
        var firstOrder = order();
        var secondOrder = order();
        long first = registered(firstOrder);
        long second = registered(secondOrder);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var secondHttp = new CountDownLatch(1);
        SERVER.enqueue(request -> {
            entered.countDown();
            try { assertThat(release.await(5, TimeUnit.SECONDS)).isTrue(); }
            catch (InterruptedException exception) { throw new IllegalStateException(exception); }
            return SERVER.accept(request);
        });
        SERVER.enqueue(request -> { secondHttp.countDown(); return SERVER.accept(request); });
        var executor = Executors.newFixedThreadPool(2);
        try {
            var firstCall = executor.submit(() -> service.submitInitial(first));
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            new TransactionTemplate(transactions).execute(status -> {
                assertThat(jdbc.queryForObject("SELECT id FROM mail_attempt WHERE id = ? FOR UPDATE NOWAIT", Long.class, first)).isEqualTo(first);
                assertThat(jdbc.queryForObject("SELECT order_id FROM shipment_notice WHERE order_id = ? FOR UPDATE NOWAIT", Long.class, firstOrder.getId())).isEqualTo(firstOrder.getId());
                return null;
            });
            var secondCall = executor.submit(() -> service.submitInitial(second));
            assertThat(secondHttp.await(150, TimeUnit.MILLISECONDS)).isFalse();
            release.countDown();
            firstCall.get(10, TimeUnit.SECONDS);
            secondCall.get(10, TimeUnit.SECONDS);
            assertThat(SERVER.requests()).hasSize(2);
        } finally { release.countDown(); executor.shutdownNow(); }
    }

    @Test void timeoutKeepsTheRequestForManualVerificationAndDoesNotRetryAutomatically() {
        var order = order();
        long id = registered(order);
        var release = new CountDownLatch(1);
        SERVER.enqueue(request -> {
            SERVER.accept(request);
            try { release.await(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            return null;
        });
        try {
            service.submitInitial(id);
            assertThat(attempts.selectById(id).getState()).isEqualTo(MailAttemptState.UNKNOWN);
            assertThat(SERVER.requests()).hasSize(1);
            assertThat(count(order.getId())).isEqualTo(1);
        } finally { release.countDown(); }
    }

    @Test void adminOnlyEndpointsValidateCsrfOwnershipAndPagination() throws Exception {
        var order = order();
        long id = registered(order);
        var customer = account(AccountRole.CUSTOMER);
        String path = "/api/admin/orders/" + order.getId() + "/shipment-notice";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).session(session(customer))).andExpect(status().isForbidden());
        mvc.perform(get(path).session(session(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderId").value(Long.toString(order.getId())))
                .andExpect(jsonPath("$.data.createdAt").value(org.hamcrest.Matchers.matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,6})?")))
                .andExpect(jsonPath("$.data.latestAttempt.id").value(Long.toString(id)))
                .andExpect(jsonPath("$.data.latestAttempt.createdAt").value(org.hamcrest.Matchers.matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,6})?")))
                .andExpect(jsonPath("$.data.latestAttempt.updatedAt").value(org.hamcrest.Matchers.matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,6})?")))
                .andExpect(jsonPath("$.data.recipientEmail").value("frozen@example.invalid"))
                .andExpect(jsonPath("$.data.latestAttempt.state").value("PENDING"))
                .andExpect(jsonPath("$.data.latestAttempt.requestKey").doesNotExist());
        mvc.perform(get(path + "/attempts?pageSize=1").session(session(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.list[0].id").value(Long.toString(id)));
        mvc.perform(get(path + "/attempts?pageSize=101").session(session(admin))).andExpect(status().isBadRequest());
        mvc.perform(post(path + "/attempts/" + id + "/verification").session(session(admin))).andExpect(status().isForbidden());
        mvc.perform(csrf(post(path + "/attempts/" + id + "/verification").session(session(customer)))).andExpect(status().isForbidden());
        mvc.perform(csrf(post(path + "/attempts/" + id + "/verification").session(session(admin)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("QUEUED"));
        assertThatThrownBy(() -> as(customer, () -> service.get(order.getId()))).isInstanceOf(AccessDeniedException.class);
        assertCode(() -> asAdmin(() -> service.verify(admin.getId(), order().getId(), id)), ErrorCode.RESOURCE_NOT_FOUND);
        var query = new MailAttemptQuery();
        assertThat(asAdmin(() -> service.listAttempts(order.getId(), query)).total()).isEqualTo(1);
    }

    @Test void generatedOpenApiDescribesStringIdentifiersBeijingTimesAndAllMailOperations() throws Exception {
        mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.MailAttemptView.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.MailAttemptView.properties.createdAt.format").value("local-date-time"))
                .andExpect(jsonPath("$.components.schemas.MailAttemptView.properties.updatedAt.format").value("local-date-time"))
                .andExpect(jsonPath("$.components.schemas.ShipmentNoticeView.properties.orderId.type").value("string"))
                .andExpect(jsonPath("$.paths['/admin/orders/{orderId}/shipment-notice'].get").exists())
                .andExpect(jsonPath("$.paths['/admin/orders/{orderId}/shipment-notice/attempts/{attemptId}/verification'].post").exists())
                .andExpect(jsonPath("$.paths['/admin/orders/{orderId}/shipment-notice/attempts/{attemptId}/retry'].post").exists());
    }

    @Test void invalidResourceIdentifiersReturnNotFoundWithoutCallingMailApi() throws Exception {
        String path = "/api/admin/orders/-1/shipment-notice";
        mvc.perform(get(path).session(session(admin))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        mvc.perform(get(path + "/attempts").session(session(admin))).andExpect(status().isNotFound());
        for (var action : List.of("verification", "retry")) {
            mvc.perform(csrf(post(path + "/attempts/0/" + action).session(session(admin))))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        }
        assertThat(SERVER.requests()).isEmpty();
    }

    private long register(RentalOrder order) { return service.register(order.getId(), "frozen@example.invalid", "S-1", order.getShippedAt()); }
    private long registered(RentalOrder order) { return new TransactionTemplate(transactions).execute(status -> register(order)); }
    private long count(long orderId) { return attempts.selectCount(Wrappers.<MailAttempt>lambdaQuery().eq(MailAttempt::getNoticeOrderId, orderId)); }
    private void setState(long id, MailAttemptState state) { attempts.update(null, Wrappers.<MailAttempt>lambdaUpdate().eq(MailAttempt::getId, id).set(MailAttempt::getState, state)); }
    private long logCount(long orderId) { return jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE entity_type = 'SHIPMENT_NOTICE' AND entity_id = ?", Long.class, orderId); }
    private String response(String id, MailAttemptState state) { return "{\"id\":\"" + id + "\",\"status\":\"" + state.name().toLowerCase(java.util.Locale.ROOT) + "\"}"; }
    private void assertOrderUnchanged(RentalOrder before) { assertThat(orders.selectById(before.getId())).usingRecursiveComparison().isEqualTo(before); }

    private RentalOrder order() {
        var customer = account(AccountRole.CUSTOMER);
        var confirmation = new CheckoutConfirmation();
        confirmation.setCustomerId(customer.getId());
        confirmation.setConfirmationKey(UUID.randomUUID());
        confirmation.setRequestContent(new CheckoutRequestContent(List.of(1L), 3, 1L));
        confirmations.insert(confirmation);
        var now = LocalDateTime.now(ZoneOffset.ofHours(8)).withNano(0);
        var order = new RentalOrder();
        order.setCustomerId(customer.getId());
        order.setConfirmationId(confirmation.getId());
        order.setStatus(OrderStatus.SHIPPED);
        order.setRentalDays(3);
        order.setRentAmount(new BigDecimal("6.00"));
        order.setDepositAmount(new BigDecimal("30.00"));
        order.setRecipientName("邮件测试");
        order.setPhone("13800138000");
        order.setAddressText("测试地址");
        order.setCreatedAt(now.minusMinutes(1));
        order.setPaymentDueAt(now.plusMinutes(4));
        order.setPaidAt(now);
        order.setPaymentResult(PaymentResult.SUCCESS);
        order.setShippingTracking("S-1");
        order.setShippedAt(now);
        order.setAutoReceiveAt(now.plusHours(72));
        orders.insert(order);
        return orders.selectById(order.getId());
    }

    private Account account(AccountRole role) {
        var account = new Account();
        account.setUsername("mail_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        account.setNickname("邮件测试");
        account.setEmail("frozen@example.invalid");
        account.setPasswordHash("not-used-for-session-fixture");
        account.setAuthVersion(0L);
        account.setRole(role);
        accounts.insert(account);
        return account;
    }

    private <T> T asAdmin(Callable<T> call) throws Exception { return as(admin, call); }
    private static <T> T as(Account account, Callable<T> call) throws Exception {
        var before = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        var principal = new AccountPrincipal(account);
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try { return call.call(); } finally { SecurityContextHolder.setContext(before); }
    }
    private MockHttpSession session(Account account) {
        var context = SecurityContextHolder.createEmptyContext();
        var principal = new AccountPrincipal(account);
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        var session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return session;
    }
    private MockHttpServletRequestBuilder csrf(MockHttpServletRequestBuilder request) throws Exception {
        var cookie = mvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(new Cookie("XSRF-TOKEN", cookie.getValue())).header("X-XSRF-TOKEN", cookie.getValue());
    }
    private static void assertCode(Callable<?> call, ErrorCode code) {
        assertThatThrownBy(call::call).isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getCode()).isEqualTo(code));
    }
}
