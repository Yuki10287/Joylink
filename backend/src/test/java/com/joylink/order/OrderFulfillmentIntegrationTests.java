package com.joylink.order;

import com.joylink.notification.LocalMailApiServer;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.joylink.account.AccountRole;
import com.joylink.account.entity.Account;
import com.joylink.account.entity.Address;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.mapper.AddressMapper;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.catalog.entity.Category;
import com.joylink.catalog.entity.Game;
import com.joylink.catalog.mapper.CategoryMapper;
import com.joylink.catalog.mapper.GameMapper;
import com.joylink.order.dto.*;
import com.joylink.order.entity.RentalOrder;
import com.joylink.order.enums.*;
import com.joylink.order.mapper.*;
import com.joylink.order.service.OrderService;
import com.joylink.shared.audit.OperationLogEntry;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.enums.*;
import com.joylink.shared.config.MockMvcContextConfiguration;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import jakarta.servlet.http.Cookie;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.autoconfigure.web.servlet.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.*;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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
class OrderFulfillmentIntegrationTests {
    private static final LocalMailApiServer mailApi =
            new LocalMailApiServer();

    @DynamicPropertySource
    static void mailConfiguration(DynamicPropertyRegistry properties) {
        properties.add("joylink.mail.api-base", mailApi::baseUrl);
        properties.add("joylink.mail.api-key", () -> "local-test-key");
    }

    @AfterAll
    static void closeMailApi() { mailApi.close(); }

    @Autowired OrderService service;
    @Autowired AccountMapper accounts;
    @Autowired AddressMapper addresses;
    @Autowired CategoryMapper categories;
    @MockitoSpyBean GameMapper games;
    @MockitoSpyBean RentalOrderMapper orders;
    @MockitoSpyBean OperationLogService logs;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    private final List<Account> admins = new ArrayList<>();

    @AfterEach void restoreRoles() {
        for (var admin : admins) jdbc.update("UPDATE account SET role = 'CUSTOMER' WHERE id = ?", admin.getId());
        SecurityContextHolder.clearContext();
    }

    @Test void entireOrderFlowPreservesFirstResultsAndRefundsOnlyDepositOnce() throws Exception {
        var customer = customer();
        var admin = admin();
        var a = game(1);
        var b = game(1);
        long id = paid(customer, a, b);
        var shipped = as(admin, () -> service.ship(admin.getId(), 0, id, new TrackingRequest(" S-1 ")));
        assertThat(shipped.order().status()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(shipped.order().autoReceiveAt()).isEqualTo(shipped.order().shippedAt().plusHours(72));
        var received = as(customer, () -> service.receive(customer.getId(), 0, id));
        assertThat(received.order().receiptSource()).isEqualTo(ReceiptSource.CUSTOMER);
        assertThat(received.order().returnDueAt()).isEqualTo(received.order().receivedAt().plusDays(3));
        var returned = as(customer, () -> service.submitReturn(customer.getId(), 0, id, new TrackingRequest(" R-1 ")));
        assertThat(returned.order().status()).isEqualTo(OrderStatus.RETURNING);
        assertThat(returned.order().refundResult()).isNull();
        assertStock(a, 1);
        assertStock(b, 1);
        var completed = as(admin, () -> service.completeReturn(admin.getId(), 0, id));
        assertThat(completed.order().status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(completed.order().rentAmount()).isEqualByComparingTo("12.00");
        assertThat(completed.order().refundAmount()).isEqualByComparingTo("60.00");
        assertThat(completed.order().refundedAt()).isEqualTo(completed.order().completedAt());
        assertStock(a, 0);
        assertStock(b, 0);
        assertThat(as(admin, () -> service.ship(admin.getId(), 0, id, new TrackingRequest("DIFFERENT")))).isEqualTo(completed);
        assertThat(as(customer, () -> service.receive(customer.getId(), 0, id))).isEqualTo(completed);
        assertThat(as(customer, () -> service.submitReturn(customer.getId(), 0, id, new TrackingRequest("DIFFERENT")))).isEqualTo(completed);
        assertThat(as(admin, () -> service.completeReturn(admin.getId(), 0, id))).isEqualTo(completed);
        assertThat(completed.order().shippingTracking()).isEqualTo("S-1");
        assertThat(completed.order().returnTracking()).isEqualTo("R-1");
        assertThat(stateLogCount(id)).isEqualTo(6);
    }

    @Test void fulfillmentEnforcesRolesOwnershipSessionVersionAndLegalStates() throws Exception {
        var customer = customer();
        var other = customer();
        var admin = admin();
        long id = create(customer, game(1)).order().id();
        assertCode(() -> as(admin, () -> service.ship(admin.getId(), 0, id, new TrackingRequest("S"))), ErrorCode.ORDER_STATE_CONFLICT);
        assertCode(() -> as(customer, () -> service.receive(customer.getId(), 0, id)), ErrorCode.ORDER_STATE_CONFLICT);
        assertCode(() -> as(customer, () -> service.submitReturn(customer.getId(), 0, id, new TrackingRequest("R"))), ErrorCode.ORDER_STATE_CONFLICT);
        assertCode(() -> as(admin, () -> service.completeReturn(admin.getId(), 0, id)), ErrorCode.ORDER_STATE_CONFLICT);
        as(customer, () -> service.pay(customer.getId(), 0, id));
        assertThatThrownBy(() -> as(customer, () -> service.ship(customer.getId(), 0, id, new TrackingRequest("S"))))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> as(admin, () -> service.receive(customer.getId(), 0, id))).isInstanceOf(AccessDeniedException.class);
        assertCode(() -> as(admin, () -> service.ship(admin.getId(), 1, id, new TrackingRequest("S"))), ErrorCode.AUTHENTICATION_REQUIRED);
        as(admin, () -> service.ship(admin.getId(), 0, id, new TrackingRequest("S")));
        assertCode(() -> as(other, () -> service.receive(other.getId(), 0, id)), ErrorCode.RESOURCE_NOT_FOUND);
        assertCode(() -> as(other, () -> service.submitReturn(other.getId(), 0, id, new TrackingRequest("R"))), ErrorCode.RESOURCE_NOT_FOUND);
        assertCode(() -> as(customer, () -> service.receive(customer.getId(), 1, id)), ErrorCode.AUTHENTICATION_REQUIRED);
        assertCode(() -> as(customer, () -> service.cancel(customer.getId(), 0, id)), ErrorCode.ORDER_STATE_CONFLICT);
        for (String invalid : Arrays.asList(null, "", "  ", "X".repeat(256))) {
            assertThatThrownBy(() -> as(admin, () -> service.ship(admin.getId(), 0, id, new TrackingRequest(invalid))))
                    .isInstanceOf(ConstraintViolationException.class);
        }
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.SHIPPED);
    }

    @Test void httpRejectsPartialReturnsAndExposesFulfillmentFields() throws Exception {
        var customer = customer();
        var admin = admin();
        long id = paid(customer, game(1), game(1));
        write(post("/api/admin/orders/{id}/shipment", id).session(session(admin)), Map.of("tracking", "S"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.shippingTracking").value("S"))
                .andExpect(jsonPath("$.data.shippedAt").isString());
        write(post("/api/orders/{id}/receipt", id).session(session(customer)), null).andExpect(status().isOk());
        write(post("/api/orders/{id}/return", id).session(session(customer)), Map.of("tracking", "R", "gameIds", List.of(1)))
                .andExpect(status().isBadRequest());
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.RENTING);
        write(post("/api/orders/{id}/return", id).session(session(customer)), Map.of("tracking", " "))
                .andExpect(status().isBadRequest());
        write(post("/api/orders/{id}/return", id).session(session(customer)), Map.of("tracking", "R"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.returnTracking").value("R"));
        write(post("/api/admin/orders/{id}/return-completion", id).session(session(admin)), Map.of("gameIds", List.of(1)))
                .andExpect(status().isBadRequest());
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.RETURNING);
        write(post("/api/admin/orders/{id}/return-completion", id).session(session(admin)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.refundAmount").value("60.00"));
        mvc.perform(post("/api/orders/{id}/return", id).session(session(customer)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tracking\":\"R\"}")).andExpect(status().isForbidden());
    }

    @Test void cancellationAndShipmentCompeteForOneLegalResult() throws Exception {
        var customer = customer();
        var admin = admin();
        for (int i = 0; i < 4; i++) {
            var game = game(1);
            long id = paid(customer, game);
            var results = race(customer, () -> service.cancel(customer.getId(), 0, id),
                    () -> as(admin, () -> service.ship(admin.getId(), 0, id, new TrackingRequest("S"))));
            assertThat(results.stream().filter(OrderView.class::isInstance)).hasSize(1);
            assertThat(results.stream().filter(BusinessException.class::isInstance)).hasSize(1);
            boolean shipped = orders.selectById(id).getStatus() == OrderStatus.SHIPPED;
            assertStock(game, shipped ? 1 : 0);
            assertThat(stateLogCount(id)).isEqualTo(3);
        }
    }

    @Test void concurrentShipmentAndReturnCompletionEachTakeEffectOnce() throws Exception {
        var customer = customer();
        var admin = admin();
        var game = game(1);
        long id = paid(customer, game);
        var ships = race(admin, () -> service.ship(admin.getId(), 0, id, new TrackingRequest("FIRST")),
                () -> service.ship(admin.getId(), 0, id, new TrackingRequest("SECOND")));
        assertThat(ships.get(0)).isEqualTo(ships.get(1));
        as(customer, () -> service.receive(customer.getId(), 0, id));
        var returns = race(customer, () -> service.submitReturn(customer.getId(), 0, id, new TrackingRequest("R1")),
                () -> service.submitReturn(customer.getId(), 0, id, new TrackingRequest("R2")));
        assertThat(returns.get(0)).isEqualTo(returns.get(1));
        var completions = race(admin, () -> service.completeReturn(admin.getId(), 0, id),
                () -> service.completeReturn(admin.getId(), 0, id));
        assertThat(completions.get(0)).isEqualTo(completions.get(1));
        assertStock(game, 0);
        assertThat(stateLogCount(id)).isEqualTo(6);
    }

    @Test void delayedAndConcurrentReceiptUseOriginalDeadlineAndOneEvent() throws Exception {
        var customer = customer();
        var admin = admin();
        long id = shipped(customer, admin, game(1));
        moveShipmentIntoPast(id, 74);
        var due = orders.selectById(id).getAutoReceiveAt();
        race(customer, () -> service.receive(customer.getId(), 0, id), () -> { service.receiveDueOrders(); return null; });
        var received = orders.selectById(id);
        assertThat(received.getReceivedAt()).isEqualTo(due);
        assertThat(received.getReceiptSource()).isEqualTo(ReceiptSource.SYSTEM);
        assertThat(received.getReturnDueAt()).isEqualTo(due.plusDays(3));
        assertThat(stateLogCount(id)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT occurred_at FROM operation_log WHERE entity_id = ? AND action = 'ORDER_STATE_CHANGED' AND JSON_UNQUOTE(JSON_EXTRACT(detail, '$.to_status')) = 'RENTING'",
                LocalDateTime.class, id)).isEqualTo(due);
        var first = as(customer, () -> service.submitReturn(customer.getId(), 0, id, new TrackingRequest("R")));
        service.receiveDueOrders();
        assertThat(as(customer, () -> service.receive(customer.getId(), 0, id))).isEqualTo(first);
    }

    @Test void exactReceiptDeadlineBecomesSystemReceiptAndBeforeDeadlineStaysCustomer() throws Exception {
        var customer = customer();
        var admin = admin();
        for (boolean exact : List.of(false, true)) {
            long id = shipped(customer, admin, game(1));
            var due = orders.selectById(id).getAutoReceiveAt();
            doReturn(exact ? due : due.minusNanos(1000)).when(orders).currentTime();
            try {
                var result = as(customer, () -> service.receive(customer.getId(), 0, id));
                assertThat(result.order().receivedAt()).isEqualTo(exact ? due : due.minusNanos(1000));
                assertThat(result.order().receiptSource()).isEqualTo(exact ? ReceiptSource.SYSTEM : ReceiptSource.CUSTOMER);
            } finally { reset(orders); }
        }
    }

    @Test void overdueBoundariesFreezeAtReturnSubmissionAndDoNotChangeDepositRefund() throws Exception {
        var customer = customer();
        var admin = admin();
        long[] offsets = {-1, 0, 1, 86400, 86401, 172800};
        long[] expected = {0, 0, 1, 1, 2, 2};
        for (int i = 0; i < offsets.length; i++) {
            long id = shipped(customer, admin, game(1));
            as(customer, () -> service.receive(customer.getId(), 0, id));
            var due = orders.selectById(id).getReturnDueAt();
            doReturn(due.plusSeconds(offsets[i])).when(orders).currentTime();
            var returned = as(customer, () -> service.submitReturn(customer.getId(), 0, id, new TrackingRequest("R")));
            assertThat(returned.order().overdueDays()).isEqualTo(expected[i]);
            doReturn(due.plusDays(10)).when(orders).currentTime();
            assertThat(as(customer, () -> service.get(customer.getId(), id)).order().overdueDays()).isEqualTo(expected[i]);
            var completed = as(admin, () -> service.completeReturn(admin.getId(), 0, id));
            assertThat(completed.order().refundAmount()).isEqualByComparingTo("30.00");
            assertThat(completed.order().overdueDays()).isEqualTo(expected[i]);
            reset(orders);
        }
        var overdue = new OrderQuery();
        overdue.setOverdue(true);
        assertThat(as(customer, () -> service.list(customer.getId(), overdue)).total()).isEqualTo(4);
        overdue.setOverdue(false);
        assertThat(as(customer, () -> service.list(customer.getId(), overdue)).total()).isEqualTo(2);
    }

    @Test void shipmentLogFailureRollsBackOrder() throws Exception {
        var customer = customer();
        var admin = admin();
        long id = paid(customer, game(1));
        failNextStateLog();
        assertThatThrownBy(() -> as(admin, () -> service.ship(admin.getId(), 0, id, new TrackingRequest("S"))))
                .isInstanceOf(IllegalStateException.class);
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.PENDING_SHIPMENT);
        assertThat(orders.selectById(id).getShippedAt()).isNull();
        assertThat(orders.selectById(id).getShippingTracking()).isNull();
        assertThat(orders.selectById(id).getAutoReceiveAt()).isNull();
    }

    @Test void completionFailureRollsBackAllStockRefundAndStateThenRetrySucceeds() throws Exception {
        var customer = customer();
        var admin = admin();
        var a = game(1);
        var b = game(1);
        long id = shipped(customer, admin, a, b);
        as(customer, () -> service.receive(customer.getId(), 0, id));
        as(customer, () -> service.submitReturn(customer.getId(), 0, id, new TrackingRequest("R")));
        failNextStateLog();
        assertThatThrownBy(() -> as(admin, () -> service.completeReturn(admin.getId(), 0, id))).isInstanceOf(IllegalStateException.class);
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.RETURNING);
        assertThat(orders.selectById(id).getRefundedAt()).isNull();
        assertStock(a, 1);
        assertStock(b, 1);
        as(admin, () -> service.completeReturn(admin.getId(), 0, id));
        assertStock(a, 0);
        assertStock(b, 0);
    }

    private Account admin() {
        var admin = customer();
        admin.setRole(AccountRole.ADMIN);
        accounts.updateById(admin);
        admins.add(admin);
        return admin;
    }

    private long paid(Account customer, Game... games) throws Exception {
        long id = create(customer, games).order().id();
        as(customer, () -> service.pay(customer.getId(), 0, id));
        return id;
    }

    private long shipped(Account customer, Account admin, Game... games) throws Exception {
        long id = paid(customer, games);
        as(admin, () -> service.ship(admin.getId(), 0, id, new TrackingRequest("S")));
        return id;
    }

    private void moveShipmentIntoPast(long id, int hours) {
        jdbc.update("""
            UPDATE rental_order SET created_at = CURRENT_TIMESTAMP(6) - INTERVAL ? HOUR - INTERVAL 1 MINUTE,
              payment_due_at = CURRENT_TIMESTAMP(6) - INTERVAL ? HOUR + INTERVAL 4 MINUTE,
              paid_at = CURRENT_TIMESTAMP(6) - INTERVAL ? HOUR, shipped_at = CURRENT_TIMESTAMP(6) - INTERVAL ? HOUR,
              auto_receive_at = CURRENT_TIMESTAMP(6) - INTERVAL ? HOUR + INTERVAL 72 HOUR WHERE id = ?
            """, hours, hours, hours, hours, hours, id);
    }

    private Account customer() {
        var customer = new Account();
        customer.setUsername("order_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        customer.setNickname("订单测试");
        customer.setEmail("order@example.invalid");
        customer.setPasswordHash("not-used-for-session-fixture");
        customer.setAuthVersion(0L);
        customer.setRole(AccountRole.CUSTOMER);
        accounts.insert(customer);
        return customer;
    }

    private long address(Account customer) {
        var address = new Address();
        address.setCustomerId(customer.getId());
        address.setRecipientName("订单收件人");
        address.setPhone("13800138000");
        address.setAddressText("南京市测试街道一号");
        addresses.insert(address);
        return address.getId();
    }

    private Game game(int stock) {
        var category = new Category();
        category.setName("订单测试分类");
        category.setEnabled(true);
        categories.insert(category);
        var game = new Game();
        game.setCategoryId(category.getId());
        game.setName("订单测试游戏");
        game.setLanguages(List.of("中文"));
        game.setMinPlayers(1);
        game.setMaxPlayers(1);
        game.setDailyRent(new BigDecimal("2.00"));
        game.setDeposit(new BigDecimal("30.00"));
        game.setPublished(true);
        game.setTotalStock(stock);
        game.setOccupiedStock(0);
        games.insert(game);
        return game;
    }

    private CreateOrderRequest confirmed(Account customer, int days, Game... games) throws Exception {
        var content = new CheckoutRequest(Arrays.stream(games).map(Game::getId).toList(), days, address(customer));
        var key = UUID.randomUUID();
        as(customer, () -> service.confirm(customer.getId(), 0, key, content));
        return new CreateOrderRequest(key, content);
    }

    private OrderView create(Account customer, Game... games) throws Exception {
        var request = confirmed(customer, 3, games);
        return as(customer, () -> service.create(customer.getId(), 0, request));
    }

    private long stateLogCount(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE entity_id = ? AND action = 'ORDER_STATE_CHANGED'", Long.class, id);
    }

    private void assertStock(Game game, int occupied) {
        assertThat(games.selectById(game.getId()).getOccupiedStock()).isEqualTo(occupied);
    }

    private void failNextStateLog() {
        var once = new AtomicBoolean(true);
        OperationLogService target = AopTestUtils.getUltimateTargetObject(logs);
        doAnswer(call -> {
            OperationLogEntry entry = call.getArgument(0);
            if (entry.action() == OperationAction.ORDER_STATE_CHANGED && once.compareAndSet(true, false)) {
                throw new IllegalStateException("Injected state-log failure");
            }
            return call.callRealMethod();
        }).when(target).append(any());
    }

    private static <T> T as(Account customer, Callable<T> action) throws Exception {
        var before = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        var principal = new AccountPrincipal(customer);
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try { return action.call(); } finally { SecurityContextHolder.setContext(before); }
    }

    private static void assertCode(Callable<?> action, ErrorCode code) {
        assertThatThrownBy(action::call).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    private List<Object> race(Account customer, Callable<?> first, Callable<?> second) throws Exception {
        var ready = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var tasks = List.of(first, second).stream().map(action -> executor.submit(() -> {
                ready.await(10, TimeUnit.SECONDS);
                try { return as(customer, action); } catch (BusinessException e) { return e; }
            })).toList();
            var results = new ArrayList<Object>();
            for (var result : tasks) results.add(result.get(20, TimeUnit.SECONDS));
            return results;
        } finally { executor.shutdownNow(); }
    }

    private MockHttpSession session(Account customer) {
        var principal = new AccountPrincipal(customer);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        var session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return session;
    }

    private ResultActions write(MockHttpServletRequestBuilder request, Object body) throws Exception {
        var csrf = mvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        request.cookie(new Cookie("XSRF-TOKEN", csrf.getValue())).header("X-XSRF-TOKEN", csrf.getValue());
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        return mvc.perform(request);
    }
}
