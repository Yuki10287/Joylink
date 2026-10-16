package com.joylink.notification;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.account.AccountRole;
import com.joylink.account.entity.Account;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.notification.entity.MailAttempt;
import com.joylink.notification.entity.ShipmentNotice;
import com.joylink.notification.enums.MailAttemptState;
import com.joylink.notification.mapper.MailAttemptMapper;
import com.joylink.notification.mapper.ShipmentNoticeMapper;
import com.joylink.notification.service.ShipmentNoticeService;
import com.joylink.order.dto.TrackingRequest;
import com.joylink.order.entity.CheckoutConfirmation;
import com.joylink.order.entity.CheckoutRequestContent;
import com.joylink.order.entity.RentalOrder;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.enums.PaymentResult;
import com.joylink.order.mapper.CheckoutConfirmationMapper;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.service.OrderService;
import com.joylink.shared.audit.OperationLogEntry;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "JOYLINK_PERSISTENCE_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_persistence_test")
@SpringBootTest(properties = {
        "spring.config.import=", "joylink.order.expiry-cron=-", "joylink.order.receipt-cron=-",
        "spring.datasource.url=${JOYLINK_PERSISTENCE_TEST_DB_URL}?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&useAffectedRows=false&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}", "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ShipmentOrderIntegrationTests {
    private static final LocalMailApiServer SERVER = new LocalMailApiServer();
    @DynamicPropertySource static void mailProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.config.import", () -> "");
        properties.add("joylink.mail.api-base", SERVER::baseUrl);
        properties.add("joylink.mail.api-key", () -> "local-test-key");
    }
    @AfterAll static void closeServer() { SERVER.close(); }

    @Autowired OrderService orders;
    @Autowired ShipmentNoticeService mail;
    @Autowired RentalOrderMapper orderRows;
    @Autowired AccountMapper accounts;
    @Autowired CheckoutConfirmationMapper confirmations;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean ShipmentNoticeMapper notices;
    @MockitoSpyBean MailAttemptMapper attempts;
    @MockitoSpyBean MailApiClient client;
    @MockitoSpyBean OperationLogService logs;
    private Account admin;

    @BeforeEach void setup() { SERVER.reset(); admin = account(AccountRole.ADMIN); }
    @AfterEach void clearSecurity() {
        jdbc.update("UPDATE account SET role = 'CUSTOMER' WHERE id = ?", admin.getId());
        SecurityContextHolder.clearContext();
    }

    @Test void onlyFirstShipmentSubmitsAfterItsDatabaseTransactionAndResourcesHaveEnded() throws Exception {
        var order = paidOrder();
        var outsideTransaction = new AtomicBoolean();
        doAnswer(call -> {
            outsideTransaction.set(!TransactionSynchronizationManager.isActualTransactionActive()
                    && TransactionSynchronizationManager.getResourceMap().isEmpty());
            return call.callRealMethod();
        }).when(client).submit(any(), any(), any(), any());
        var committedAndUnlocked = new AtomicBoolean();
        SERVER.enqueue(request -> {
            new TransactionTemplate(transactions).execute(status -> {
                assertThat(jdbc.queryForObject("SELECT status FROM rental_order WHERE id = ? FOR UPDATE NOWAIT", String.class, order.getId())).isEqualTo("SHIPPED");
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM shipment_notice WHERE order_id = ?", Long.class, order.getId())).isEqualTo(1);
                assertThat(jdbc.queryForObject("SELECT state FROM mail_attempt WHERE notice_order_id = ? FOR UPDATE NOWAIT", String.class, order.getId())).isEqualTo("PENDING");
                committedAndUnlocked.set(true);
                return null;
            });
            return SERVER.accept(request);
        });
        var first = asAdmin(() -> orders.ship(admin.getId(), 0, order.getId(), new TrackingRequest(" S-1 ")));
        var replay = asAdmin(() -> orders.ship(admin.getId(), 0, order.getId(), new TrackingRequest("different")));
        assertThat(replay).isEqualTo(first);
        assertThat(first.order().shippingTracking()).isEqualTo("S-1");
        assertThat(first.order().autoReceiveAt()).isEqualTo(first.order().shippedAt().plusHours(72));
        assertThat(outsideTransaction).isTrue();
        assertThat(committedAndUnlocked).isTrue();
        assertThat(SERVER.requests()).hasSize(1);
        assertThat(count(order.getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE entity_id = ? AND action = 'ORDER_STATE_CHANGED'", Long.class, order.getId())).isEqualTo(1);
    }

    @Test void concurrentShipmentCreatesOneNoticeAndMakesOneSubmission() throws Exception {
        var order = paidOrder();
        var barrier = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Object> action = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return asAdmin(() -> orders.ship(admin.getId(), 0, order.getId(), new TrackingRequest("S-1")));
            };
            var a = executor.submit(action);
            var b = executor.submit(action);
            assertThat(a.get(10, TimeUnit.SECONDS)).isEqualTo(b.get(10, TimeUnit.SECONDS));
            assertThat(SERVER.requests()).hasSize(1);
            assertThat(count(order.getId())).isEqualTo(1);
            assertThat(notices.selectById(order.getId())).isNotNull();
        } finally { executor.shutdownNow(); }
    }

    @Test void notificationInsertFailureRollsBackShipmentAndDoesNotCallApi() {
        var order = paidOrder();
        doThrow(new IllegalStateException("Injected notice failure")).when(notices).insert(any(ShipmentNotice.class));
        assertThatThrownBy(() -> asAdmin(() -> orders.ship(admin.getId(), 0, order.getId(), new TrackingRequest("S-1"))))
                .isInstanceOf(IllegalStateException.class);
        assertUnshipped(order);
    }

    @Test void initialRequestInsertFailureAlsoRollsBackTheNoticeAndShipment() {
        var order = paidOrder();
        doThrow(new IllegalStateException("Injected attempt failure")).when(attempts).insert(any(MailAttempt.class));
        assertThatThrownBy(() -> asAdmin(() -> orders.ship(admin.getId(), 0, order.getId(), new TrackingRequest("S-1"))))
                .isInstanceOf(IllegalStateException.class);
        assertUnshipped(order);
    }

    @Test void shipmentSuccessLogFailureRollsBackNotificationAndRequestToo() {
        var order = paidOrder();
        OperationLogService target = AopTestUtils.getUltimateTargetObject(logs);
        doAnswer(call -> {
            OperationLogEntry entry = call.getArgument(0);
            if (entry.action() == OperationAction.ORDER_STATE_CHANGED) throw new IllegalStateException("Injected shipment-log failure");
            return call.callRealMethod();
        }).when(target).append(any());
        assertThatThrownBy(() -> asAdmin(() -> orders.ship(admin.getId(), 0, order.getId(), new TrackingRequest("S-1"))))
                .isInstanceOf(IllegalStateException.class);
        assertUnshipped(order);
    }

    @Test void apiRejectionDoesNotRollbackShipmentAndRetryUsesOriginalEmailAndTimes() throws Exception {
        var order = paidOrder();
        SERVER.enqueue(429, "{\"error_code\":\"daily_quota_exceeded\"}");
        var shipped = asAdmin(() -> orders.ship(admin.getId(), 0, order.getId(), new TrackingRequest("S-1")));
        var attempt = attempt(order.getId());
        assertThat(shipped.order().status()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(attempt.getState()).isEqualTo(MailAttemptState.FAILED);
        assertThat(shipped.order().autoReceiveAt()).isEqualTo(shipped.order().shippedAt().plusHours(72));
        var before = orderRows.selectById(order.getId());
        jdbc.update("UPDATE account SET email = 'new@example.invalid' WHERE id = ?", order.getCustomerId());
        var retry = asAdmin(() -> mail.retry(admin.getId(), order.getId(), attempt.getId()));
        assertThat(retry.state()).isEqualTo(MailAttemptState.QUEUED);
        assertThat(SERVER.requests().get(1).body()).isEqualTo(SERVER.requests().get(0).body());
        assertThat(SERVER.requests().get(1).body().path("to").asText()).isEqualTo("shipment@example.invalid");
        assertThat(orderRows.selectById(order.getId())).usingRecursiveComparison().isEqualTo(before);
    }

    @Test void missingApiConfigurationPreservesCommittedShipmentAndPendingRequestForVerification() throws Exception {
        var order = paidOrder();
        var unconfigured = new MailApiClient(new MailApiProperties());
        doAnswer(call -> unconfigured.submit(call.getArgument(0), call.getArgument(1), call.getArgument(2), call.getArgument(3)))
                .when(client).submit(any(), any(), any(), any());
        assertThatThrownBy(() -> asAdmin(() -> orders.ship(admin.getId(), 0, order.getId(), new TrackingRequest("S-1"))))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
        var saved = orderRows.selectById(order.getId());
        assertThat(saved.getStatus()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(saved.getAutoReceiveAt()).isEqualTo(saved.getShippedAt().plusHours(72));
        assertThat(attempt(order.getId()).getState()).isEqualTo(MailAttemptState.PENDING);
        assertThat(SERVER.requests()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE entity_type = 'SHIPMENT_NOTICE' AND entity_id = ?", Long.class, order.getId())).isZero();
        doCallRealMethod().when(client).submit(any(), any(), any(), any());
        asAdmin(() -> orders.ship(admin.getId(), 0, order.getId(), new TrackingRequest("replay")));
        assertThat(SERVER.requests()).isEmpty();
        var verified = asAdmin(() -> mail.verify(admin.getId(), order.getId(), attempt(order.getId()).getId()));
        assertThat(verified.state()).isEqualTo(MailAttemptState.QUEUED);
        assertThat(count(order.getId())).isEqualTo(1);
        assertThat(orderRows.selectById(order.getId())).usingRecursiveComparison().isEqualTo(saved);
    }

    private void assertUnshipped(RentalOrder order) {
        assertThat(orderRows.selectById(order.getId())).usingRecursiveComparison().isEqualTo(order);
        assertThat(notices.selectById(order.getId())).isNull();
        assertThat(count(order.getId())).isZero();
        assertThat(SERVER.requests()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE entity_id = ? AND action = 'ORDER_STATE_CHANGED'", Long.class, order.getId())).isZero();
    }
    private long count(long orderId) { return attempts.selectCount(Wrappers.<MailAttempt>lambdaQuery().eq(MailAttempt::getNoticeOrderId, orderId)); }
    private MailAttempt attempt(long orderId) { return attempts.selectOne(Wrappers.<MailAttempt>lambdaQuery().eq(MailAttempt::getNoticeOrderId, orderId)); }

    private RentalOrder paidOrder() {
        var customer = account(AccountRole.CUSTOMER);
        var confirmation = new CheckoutConfirmation();
        confirmation.setCustomerId(customer.getId());
        confirmation.setConfirmationKey(UUID.randomUUID());
        confirmation.setRequestContent(new CheckoutRequestContent(List.of(1L), 3, 1L));
        confirmations.insert(confirmation);
        var now = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        var order = new RentalOrder();
        order.setCustomerId(customer.getId());
        order.setConfirmationId(confirmation.getId());
        order.setStatus(OrderStatus.PENDING_SHIPMENT);
        order.setRentalDays(3);
        order.setRentAmount(new BigDecimal("6.00"));
        order.setDepositAmount(new BigDecimal("30.00"));
        order.setRecipientName("发货测试");
        order.setPhone("13800138000");
        order.setAddressText("测试地址");
        order.setCreatedAt(now.minusMinutes(1));
        order.setPaymentDueAt(now.plusMinutes(4));
        order.setPaidAt(now);
        order.setPaymentResult(PaymentResult.SUCCESS);
        orderRows.insert(order);
        return orderRows.selectById(order.getId());
    }
    private Account account(AccountRole role) {
        var account = new Account();
        account.setUsername("ship_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        account.setNickname("发货测试");
        account.setEmail("shipment@example.invalid");
        account.setPasswordHash("not-used-for-session-fixture");
        account.setAuthVersion(0L);
        account.setRole(role);
        accounts.insert(account);
        return account;
    }
    private <T> T asAdmin(Callable<T> call) throws Exception {
        var before = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        var principal = new AccountPrincipal(admin);
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try { return call.call(); } finally { SecurityContextHolder.setContext(before); }
    }
}
