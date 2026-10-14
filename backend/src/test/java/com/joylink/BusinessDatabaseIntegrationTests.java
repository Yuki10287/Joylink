package com.joylink;

import static org.assertj.core.api.Assertions.*;
import com.joylink.notification.model.EmailStatus;
import com.joylink.notification.model.ShipmentDetails;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.payment.exception.PaymentOrderNotFoundException;
import com.joylink.order.payment.service.PaymentResult;
import com.joylink.order.payment.service.PaymentService;
import com.joylink.order.service.RentalOrderService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** 只接受显式提供的专用测试库；通过真实 Spring 事务代理和 MySQL 执行业务。 */
@SpringBootTest(properties = "joylink.mail.from=sender@example.com")
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "JOYLINK_TEST_DB_URL", matches = ".+/joylink_review_test")
class BusinessDatabaseIntegrationTests {
    @org.springframework.boot.test.context.TestConfiguration
    static class MailTestConfiguration {
        @org.springframework.context.annotation.Bean
        org.springframework.mail.javamail.JavaMailSenderImpl testMailSender() {
            var sender = new org.springframework.mail.javamail.JavaMailSenderImpl();
            sender.setHost("127.0.0.1");
            sender.setDefaultEncoding("UTF-8");
            sender.getJavaMailProperties().put("mail.smtp.connectiontimeout", "2000");
            sender.getJavaMailProperties().put("mail.smtp.timeout", "2000");
            sender.getJavaMailProperties().put("mail.smtp.writetimeout", "2000");
            return sender;
        }
    }
    @Autowired org.springframework.mail.javamail.JavaMailSenderImpl testMailSender;
    @Autowired com.joylink.notification.service.ShipmentEmailService shipmentEmails;
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("JOYLINK_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("JOYLINK_TEST_DB_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("JOYLINK_TEST_DB_PASSWORD", ""));
    }

    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;
    @Autowired PaymentService payment;
    @Autowired RentalOrderService orders;
    @Autowired com.joylink.order.shipment.service.ShipmentService shipments;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired com.joylink.account.auth.service.AuthService accounts;
    @Autowired com.joylink.account.address.service.UserAddressService addresses;
    @Autowired com.joylink.order.cart.service.RentalCartService carts;
    @Autowired com.joylink.catalog.service.InventoryService inventory;

    @BeforeAll
    void schema() throws Exception {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("joylink_review_test");
        String sql = Files.readString(Path.of("../database/schema.sql"), StandardCharsets.UTF_8)
                .replace("`joylink`", "`joylink_review_test`");
        try (var connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)));
        }
    }

    @BeforeEach
    void fixture() {
        jdbc.execute("DROP TRIGGER IF EXISTS reject_payment_test");
        jdbc.execute("DROP TRIGGER IF EXISTS reject_shipment_email_test");
        jdbc.execute("DROP TRIGGER IF EXISTS reject_receipt_history_test");
        for (String table : new String[]{"rental_cart_item", "rental_cart", "user_address", "email_record", "operation_log", "order_status_history", "payment_record", "rental_order_item",
                "order_shipping_address", "rental_order", "game_inventory", "game", "category", "user_account"}) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("INSERT INTO user_account(id,email,password_hash,nickname) VALUES(7,'test@example.com','test-only','Test')");
        jdbc.update("INSERT INTO category(id,name) VALUES(1,'Test')");
        jdbc.update("INSERT INTO game(id,category_id,name,daily_rent,deposit,min_players,max_players,shelf_status) VALUES(1,1,'Test',2,10,1,1,'ON_SHELF'),(2,1,'Test 2',2,10,1,1,'ON_SHELF')");
        jdbc.update("INSERT INTO game_inventory(game_id,total_quantity,available_quantity) VALUES(1,1,1),(2,1,0)");
        order(101, 1);
    }

    void order(long id, long gameId) {
        jdbc.update("INSERT INTO rental_order(id,order_no,user_id,rental_days,rent_amount,deposit_amount,payable_amount) VALUES(?,?,7,3,6,10,16)", id, "TEST-" + id);
        jdbc.update("INSERT INTO rental_order_item(order_id,game_id,game_name_snapshot,daily_rent_snapshot,deposit_snapshot,rent_subtotal) VALUES(?,?,'Test',2,10,6)", id, gameId);
    }

    int number(String sql) { return jdbc.queryForObject(sql, Integer.class); }

    @Test
    void plusCrudRoundTripsEnumsOwnershipNullableFieldsAndGeneratedKeys() {
        var account = accounts.register(new com.joylink.account.auth.dto.RegisterRequest(
                "plus@example.com", "Plus", "valid-test-password"));
        assertThat(account.id()).isPositive();
        assertThat(account.role()).isEqualTo(com.joylink.account.auth.model.AccountRole.CUSTOMER);
        assertThat(accounts.findActiveUser(account.id())).contains(account);
        assertThat(jdbc.queryForObject("SELECT status FROM user_account WHERE id=?", String.class, account.id())).isEqualTo("ACTIVE");
        var address = addresses.create(account.id(), new com.joylink.account.address.dto.AddressRequest(
                "Tester", "12345", "Province", "City", "District", "Street", "210000", true));
        assertThat(address.id()).isPositive();
        assertThat(addresses.list(account.id())).hasSize(1);
        assertThatThrownBy(() -> addresses.update(7, address.id(), new com.joylink.account.address.dto.AddressRequest(
                "Other", "12345", "Province", "City", "District", "Street", null, false)))
                .isInstanceOf(com.joylink.account.address.exception.AddressNotFoundException.class);
        addresses.update(account.id(), address.id(), new com.joylink.account.address.dto.AddressRequest(
                "Tester", "12345", "Province", "City", "District", "New street", null, true));
        assertThat(addresses.list(account.id()).get(0).postalCode()).isNull();
        assertThat(carts.addItem(account.id(), 1).items()).hasSize(1);
        var order = orders.create(account.id(), address.id());
        assertThat(order.status()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(orders.list(account.id(), 1, 10).total()).isEqualTo(1);
        assertThat(orders.list(7, 1, 10).total()).isEqualTo(1);
        addresses.delete(account.id(), address.id());
        assertThat(addresses.list(account.id())).isEmpty();
    }

    @Test
    void moduleWritesRequireTheCoordinatingSpringTransaction() {
        assertThat(org.springframework.aop.support.AopUtils.isAopProxy(payment)).isTrue();
        assertThat(org.springframework.aop.support.AopUtils.isAopProxy(inventory)).isTrue();
        assertThatThrownBy(() -> inventory.occupyForPayment(java.util.List.of(1L)))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
        assertThatThrownBy(() -> shipmentEmails.queue(101, "customer@example.com", "Test"))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
        assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isEqualTo(1);
    }

    void prepareShipment() {
        jdbc.update("INSERT INTO user_account(id,email,password_hash,nickname,role) VALUES(8,'admin@example.com','test-only','Admin','ADMIN')");
        assertThat(payment.pay(7,101,"shipment-payment").success()).isTrue();
    }

    @Test
    void realSmtpFailureAndRetryPreserveShipmentAndPersistAttempts() throws Exception {
        prepareShipment();
        shipments.ship(8,101,"测试物流","SMTP-101");
        try (var rejected = new com.joylink.notification.LocalSmtpServer(true)) {
            testMailSender.setPort(rejected.port());
            assertThat(shipmentEmails.send(101, new ShipmentDetails("TEST-101", "测试物流", "SMTP-101")).status()).isEqualTo(EmailStatus.FAILED);
        }
        assertThat(number("SELECT COUNT(*) FROM rental_order WHERE status='SHIPPED'")).isEqualTo(1);
        assertThat(number("SELECT attempt_count FROM email_record")).isEqualTo(1);
        assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isZero();
        try (var accepted = new com.joylink.notification.LocalSmtpServer(false)) {
            testMailSender.setPort(accepted.port());
            assertThat(shipmentEmails.send(101, new ShipmentDetails("TEST-101", "测试物流", "SMTP-101")).status()).isEqualTo(EmailStatus.SENT);
            assertThat(accepted.message()).isNotBlank();
            assertThat(shipmentEmails.send(101, new ShipmentDetails("TEST-101", "测试物流", "SMTP-101")).attemptCount()).isEqualTo(2);
        }
        assertThat(number("SELECT COUNT(*) FROM email_record WHERE status='SENT' AND last_error IS NULL AND sent_at IS NOT NULL")).isEqualTo(1);
        assertThat(number("SELECT COUNT(*) FROM order_status_history WHERE to_status='SHIPPED'")).isEqualTo(1);
    }

    @Test
    void concurrentEmailRequestsHaveOneSuccessfulAttempt() throws Exception {
        prepareShipment();
        shipments.ship(8,101,"测试物流","SMTP-101");
        try (var accepted = new com.joylink.notification.LocalSmtpServer(false)) {
            testMailSender.setPort(accepted.port());
            ExecutorService pool = Executors.newFixedThreadPool(2);
            var ready = new CountDownLatch(2);
            var start = new CountDownLatch(1);
            Callable<EmailStatus> task = () -> {
                ready.countDown();
                if (!start.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("start timeout");
                return shipmentEmails.send(101, new ShipmentDetails("TEST-101", "测试物流", "SMTP-101")).status();
            };
            try {
                var first = pool.submit(task);
                var second = pool.submit(task);
                assertThat(ready.await(10,TimeUnit.SECONDS)).isTrue();
                start.countDown();
                assertThat(first.get(20,TimeUnit.SECONDS)).isEqualTo(EmailStatus.SENT);
                assertThat(second.get(20,TimeUnit.SECONDS)).isEqualTo(EmailStatus.SENT);
                assertThat(number("SELECT attempt_count FROM email_record")).isEqualTo(1);
            } finally { pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {3, 7, 14})
    void receiptStartsSavedRentalPeriodAndRetryKeepsOriginalTimes(int days) {
        jdbc.update("UPDATE rental_order SET rental_days=? WHERE id=101", days);
        prepareShipment();
        shipments.ship(8,101,"Demo","101");
        var before = jdbc.queryForObject("SELECT CURRENT_TIMESTAMP(3)", java.time.LocalDateTime.class);
        var received = orders.confirmReceipt(7,101);
        var after = jdbc.queryForObject("SELECT CURRENT_TIMESTAMP(3)", java.time.LocalDateTime.class);
        assertThat(received.status()).isEqualTo(OrderStatus.RENTING);
        assertThat(received.receivedAt()).isBetween(before, after);
        assertThat(received.returnDueAt()).isEqualTo(received.receivedAt().plusDays(days));
        int version = number("SELECT version FROM rental_order WHERE id=101");
        assertThat(orders.confirmReceipt(7,101)).isEqualTo(received);
        assertThat(orders.getById(7,101)).isEqualTo(received);
        assertThat(shipments.get(101).returnDueAt()).isEqualTo(received.returnDueAt());
        assertThat(number("SELECT version FROM rental_order WHERE id=101")).isEqualTo(version);
        assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isZero();
        assertThat(number("SELECT COUNT(*) FROM order_status_history WHERE to_status='RENTING' AND operator_user_id=7 AND operator_type='CUSTOMER'")).isEqualTo(1);
        assertThat(number("SELECT COUNT(*) FROM email_record")).isEqualTo(1);
    }

    @Test
    void receiptCannotSkipShipmentOrReopenClosedOrder() {
        for (OrderStatus state : new OrderStatus[]{OrderStatus.PENDING_PAYMENT,OrderStatus.PENDING_SHIPMENT,OrderStatus.RETURN_REQUESTED,OrderStatus.COMPLETED,OrderStatus.CANCELLED}) {
            jdbc.update("UPDATE rental_order SET status=? WHERE id=101",state.getCode());
            assertThatThrownBy(() -> orders.confirmReceipt(7,101))
                    .isInstanceOf(com.joylink.order.exception.ReceiptStateException.class);
            assertThat(number("SELECT COUNT(*) FROM rental_order WHERE received_at IS NOT NULL")).isZero();
        }
        assertThat(number("SELECT COUNT(*) FROM order_status_history")).isZero();
    }

    @Test
    void receiptChecksOwnershipAndActiveSessionAgainstRealDatabase() throws Exception {
        prepareShipment();
        shipments.ship(8,101,"Demo","101");
        assertThatThrownBy(() -> orders.confirmReceipt(8,101)).isInstanceOf(com.joylink.order.exception.OrderNotFoundException.class);
        assertThatThrownBy(() -> orders.confirmReceipt(7,999)).isInstanceOf(com.joylink.order.exception.OrderNotFoundException.class);
        jdbc.update("UPDATE user_account SET status='DISABLED' WHERE id=7");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/orders/101/receipt")
                .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID,7L))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
        assertThat(number("SELECT COUNT(*) FROM rental_order WHERE status='SHIPPED' AND received_at IS NULL")).isEqualTo(1);
    }

    @Test
    void receiptHistoryFailureRollsBackStatusDatesAndVersion() {
        prepareShipment();
        shipments.ship(8,101,"Demo","101");
        int version = number("SELECT version FROM rental_order WHERE id=101");
        jdbc.execute("CREATE TRIGGER reject_receipt_history_test BEFORE INSERT ON order_status_history FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test receipt rollback'");
        try {
            assertThatThrownBy(() -> orders.confirmReceipt(7,101)).isInstanceOf(org.springframework.dao.DataAccessException.class);
            assertThat(number("SELECT COUNT(*) FROM rental_order WHERE status='SHIPPED' AND received_at IS NULL AND return_due_at IS NULL")).isEqualTo(1);
            assertThat(number("SELECT version FROM rental_order WHERE id=101")).isEqualTo(version);
            assertThat(number("SELECT COUNT(*) FROM order_status_history WHERE to_status='RENTING'")).isZero();
        } finally { jdbc.execute("DROP TRIGGER reject_receipt_history_test"); }
    }

    @RepeatedTest(5)
    void concurrentReceiptHasOneTransitionAndOneRentalPeriod() throws Exception {
        prepareShipment();
        shipments.ship(8,101,"Demo","101");
        int version = number("SELECT version FROM rental_order WHERE id=101");
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<com.joylink.order.dto.OrderResponse> task = () -> {
            ready.countDown();
            if (!start.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("start timeout");
            return orders.confirmReceipt(7,101);
        };
        try {
            var first = pool.submit(task);
            var second = pool.submit(task);
            assertThat(ready.await(10,TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(15,TimeUnit.SECONDS)).isEqualTo(second.get(15,TimeUnit.SECONDS));
            assertThat(number("SELECT version FROM rental_order WHERE id=101")).isEqualTo(version+1);
            assertThat(number("SELECT COUNT(*) FROM order_status_history WHERE to_status='RENTING'")).isEqualTo(1);
        } finally { pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
    }

    @Test
    void shipmentPersistsLogisticsAuditAndPendingEmailWithoutDeductingAgain() {
        prepareShipment();
        var result = shipments.ship(8,101," 测试快递 "," DEMO-101 ");
        assertThat(result.status()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(result.shipment().carrier()).isEqualTo("测试快递");
        assertThat(result.shipment().trackingNo()).isEqualTo("DEMO-101");
        assertThat(result.shipment().shippedAt()).isNotNull();
        assertThat(orders.getById(7,101).shipment()).isEqualTo(result.shipment());
        assertThat(shipments.ship(8,101,"测试快递","DEMO-101").shipment()).isEqualTo(result.shipment());
        assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isZero();
        assertThat(number("SELECT COUNT(*) FROM order_status_history WHERE to_status='SHIPPED' AND operator_user_id=8")).isEqualTo(1);
        assertThat(number("SELECT COUNT(*) FROM operation_log WHERE action='SHIP_ORDER' AND actor_user_id=8")).isEqualTo(1);
        assertThat(number("SELECT COUNT(*) FROM email_record WHERE status='PENDING' AND attempt_count=0 AND sent_at IS NULL AND recipient='test@example.com'")).isEqualTo(1);
        assertThatThrownBy(() -> shipments.ship(8,101,"测试快递","CHANGED"))
                .isInstanceOf(com.joylink.order.shipment.exception.ShipmentStateException.class);
        assertThat(shipments.get(101).shipment()).isEqualTo(result.shipment());
    }

    @Test
    void shipmentCannotSkipPaymentAndValidatesInput() {
        assertThatThrownBy(() -> shipments.ship(8,101,"测试快递","DEMO"))
                .isInstanceOf(com.joylink.order.shipment.exception.ShipmentStateException.class);
        for (String carrier : new String[]{null," ","x".repeat(81),"bad\ncarrier"}) {
            assertThatThrownBy(() -> shipments.ship(8,101,carrier,"DEMO"))
                    .isInstanceOf(com.joylink.order.exception.InvalidOrderRequestException.class);
        }
        assertThatThrownBy(() -> shipments.ship(8,999,"测试快递","DEMO"))
                .isInstanceOf(com.joylink.order.exception.OrderNotFoundException.class);
        assertThat(number("SELECT COUNT(*) FROM operation_log")).isZero();
        assertThat(number("SELECT COUNT(*) FROM email_record")).isZero();
    }

    @Test
    void pendingEmailFailureRollsBackShipmentHistoryAndAudit() {
        prepareShipment();
        jdbc.execute("CREATE TRIGGER reject_shipment_email_test BEFORE INSERT ON email_record FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test shipment rollback'");
        try {
            assertThatThrownBy(() -> shipments.ship(8,101,"测试快递","DEMO"))
                    .isInstanceOf(org.springframework.dao.DataAccessException.class);
            assertThat(number("SELECT COUNT(*) FROM rental_order WHERE status='PENDING_SHIPMENT' AND shipped_at IS NULL AND outbound_tracking_no IS NULL")).isEqualTo(1);
            assertThat(number("SELECT COUNT(*) FROM operation_log")).isZero();
            assertThat(number("SELECT COUNT(*) FROM email_record")).isZero();
            assertThat(number("SELECT COUNT(*) FROM order_status_history WHERE to_status='SHIPPED'")).isZero();
            assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isZero();
        } finally { jdbc.execute("DROP TRIGGER reject_shipment_email_test"); }
    }

    @RepeatedTest(5)
    void concurrentShipmentOnlyWritesOneEvent() throws Exception {
        prepareShipment();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<com.joylink.order.dto.OrderResponse> task = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("start timeout");
            return shipments.ship(8,101,"测试快递","DEMO");
        };
        try {
            var first = pool.submit(task);
            var second = pool.submit(task);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(20,TimeUnit.SECONDS).shipment()).isEqualTo(second.get(20,TimeUnit.SECONDS).shipment());
            assertThat(number("SELECT COUNT(*) FROM email_record")).isEqualTo(1);
            assertThat(number("SELECT COUNT(*) FROM operation_log")).isEqualTo(1);
            assertThat(number("SELECT COUNT(*) FROM order_status_history WHERE to_status='SHIPPED'")).isEqualTo(1);
        } finally { pool.shutdownNow(); pool.awaitTermination(10, TimeUnit.SECONDS); }
    }

    @Test
    void adminPagingFiltersAndLimitsResults() {
        prepareShipment();
        for (int i=102;i<=112;i++) order(i,1);
        assertThat(shipments.list(null,1,10).items()).hasSize(10);
        assertThat(shipments.list(null,2,10).items()).hasSize(2);
        var pending = shipments.list(OrderStatus.PENDING_SHIPMENT,1,10);
        assertThat(pending.total()).isEqualTo(1);
        assertThat(pending.items()).extracting("id").containsExactly(101L);
        assertThatThrownBy(() -> shipments.list(null,1,51)).isInstanceOf(com.joylink.order.exception.InvalidOrderRequestException.class);
        assertThatThrownBy(() -> OrderStatus.valueOf("FAKE")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void httpAdminAuthorizationAndShipmentRoundTrip() throws Exception {
        prepareShipment();
        var customer = new org.springframework.mock.web.MockHttpSession();
        customer.setAttribute(com.joylink.shared.security.SessionKeys.USER_ID,7L);
        var admin = new org.springframework.mock.web.MockHttpSession();
        admin.setAttribute(com.joylink.shared.security.SessionKeys.USER_ID,8L);
        for (String path : new String[]{"/api/admin/orders","/api/admin/orders/101"}) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path).session(customer))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path).session(admin))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }
        String body = "{\"carrier\":\"测试快递\",\"trackingNo\":\"DEMO\"}";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/admin/orders/101/shipment")
                .session(customer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        assertThat(number("SELECT COUNT(*) FROM email_record")).isZero();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/admin/orders/101/shipment")
                .session(admin).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.shipment.trackingNo").value("DEMO"));
        jdbc.update("UPDATE user_account SET role='CUSTOMER' WHERE id=8");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/orders").session(admin))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        jdbc.update("UPDATE user_account SET status='DISABLED' WHERE id=8");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/orders").session(admin))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
        assertThat(admin.isInvalid()).isTrue();
    }

    @Test
    void disabledAccountWithOldSessionCannotUseAnyBusinessEndpoint() throws Exception {
        jdbc.update("UPDATE user_account SET status='DISABLED' WHERE id=7");
        for (String path : new String[]{"/api/cart", "/api/addresses", "/api/orders", "/api/orders/101/payment/request"}) {
            var session = new org.springframework.mock.web.MockHttpSession();
            session.setAttribute(com.joylink.shared.security.SessionKeys.USER_ID, 7L);
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path).session(session))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
            assertThat(session.isInvalid()).isTrue();
        }
    }

    @Test
    void failedPaymentSurvivesRefreshAndRetryAndNeverDoubleCharges() {
        jdbc.update("UPDATE game_inventory SET available_quantity=0 WHERE game_id=1");
        // 模拟旧版本曾使用随机请求号留下的失败记录。
        assertThat(payment.pay(7, 101, "old-browser-request").success()).isFalse();
        assertThat(number("SELECT COUNT(*) FROM payment_record WHERE status='FAILED'")).isEqualTo(1);
        String recovered = payment.requestNo(7, 101);
        assertThat(recovered).isEqualTo("old-browser-request");
        jdbc.update("UPDATE game_inventory SET available_quantity=1 WHERE game_id=1");
        assertThat(payment.pay(7, 101, recovered).success()).isTrue();
        assertThat(payment.pay(7, 101, payment.requestNo(7, 101)).success()).isTrue();
        assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isZero();
        assertThat(number("SELECT COUNT(*) FROM order_status_history")).isEqualTo(1);
        assertThat(number("SELECT attempt_count FROM payment_record")).isEqualTo(2);
    }

    @Test
    void anotherUserCannotReadRequestNumberOrPay() {
        assertThatThrownBy(() -> payment.requestNo(8,101)).isInstanceOf(PaymentOrderNotFoundException.class);
        assertThatThrownBy(() -> payment.pay(8,101,"test")).isInstanceOf(PaymentOrderNotFoundException.class);
        assertThat(number("SELECT COUNT(*) FROM payment_record")).isZero();
    }

    @Test
    void oneUnavailableItemLeavesAllStockUntouched() {
        jdbc.update("INSERT INTO rental_order_item(order_id,game_id,game_name_snapshot,daily_rent_snapshot,deposit_snapshot,rent_subtotal) VALUES(101,2,'Test 2',2,10,6)");
        jdbc.update("UPDATE rental_order SET rent_amount=12,deposit_amount=20,payable_amount=32 WHERE id=101");
        assertThat(payment.pay(7,101,payment.requestNo(7,101)).success()).isFalse();
        assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isEqualTo(1);
        assertThat(number("SELECT COUNT(*) FROM rental_order WHERE status='PENDING_PAYMENT'")).isEqualTo(1);
    }

    @Test
    void databaseErrorAfterStockUpdateRollsBackEveryWrite() {
        jdbc.execute("CREATE TRIGGER reject_payment_test BEFORE UPDATE ON rental_order FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test rollback'");
        try {
            assertThatThrownBy(() -> payment.pay(7,101,payment.requestNo(7,101)))
                    .isInstanceOf(org.springframework.dao.DataAccessException.class);
            assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isEqualTo(1);
            assertThat(number("SELECT COUNT(*) FROM payment_record")).isZero();
            assertThat(number("SELECT COUNT(*) FROM order_status_history")).isZero();
            assertThat(number("SELECT COUNT(*) FROM rental_order WHERE status='PENDING_PAYMENT'")).isEqualTo(1);
        } finally { jdbc.execute("DROP TRIGGER reject_payment_test"); }
    }

    @RepeatedTest(10)
    void concurrentOrdersCompeteForLastCopy() throws Exception {
        order(102,1);
        var results = concurrent(101,102);
        assertThat(results.stream().filter(PaymentResult::success).count()).isEqualTo(1);
        assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isZero();
        assertThat(number("SELECT COUNT(*) FROM rental_order WHERE status='PENDING_SHIPMENT'")).isEqualTo(1);
        assertThat(number("SELECT COUNT(*) FROM payment_record WHERE status='FAILED'")).isEqualTo(1);
    }

    @RepeatedTest(10)
    void simultaneousSameOrderRequestsDeductOnlyOnce() throws Exception {
        assertThat(concurrent(101,101)).allMatch(PaymentResult::success);
        assertThat(number("SELECT available_quantity FROM game_inventory WHERE game_id=1")).isZero();
        assertThat(number("SELECT COUNT(*) FROM payment_record")).isEqualTo(1);
        assertThat(number("SELECT COUNT(*) FROM order_status_history")).isEqualTo(1);
    }

    java.util.List<PaymentResult> concurrent(long first, long second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var futures = new java.util.ArrayList<Future<PaymentResult>>();
            for (long id : new long[]{first,second}) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("start timeout");
                    return payment.pay(7,id,"joylink-order-" + id);
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return java.util.List.of(futures.get(0).get(20, TimeUnit.SECONDS), futures.get(1).get(20, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); pool.awaitTermination(10, TimeUnit.SECONDS); }
    }

    @Test
    void pagesAreBoundedStableAndOwnerScoped() {
        for (int i=102;i<=112;i++) order(i,1);
        var first = orders.list(7,1,10);
        var second = orders.list(7,2,10);
        assertThat(first.total()).isEqualTo(12);
        assertThat(first.items()).hasSize(10);
        assertThat(second.items()).hasSize(2);
        assertThat(first.items()).extracting("id").doesNotContainAnyElementsOf(
                second.items().stream().map(x -> (Object)x.id()).toList());
        assertThat(orders.list(8,1,10).items()).isEmpty();
    }
}
