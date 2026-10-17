package com.joylink.operations;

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

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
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
import com.joylink.order.mapper.OrderStatisticsMapper;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.service.OrderService;
import com.joylink.order.service.OrderStatisticsService;
import com.joylink.shared.audit.*;
import com.joylink.shared.audit.enums.*;
import com.joylink.shared.config.MockMvcContextConfiguration;
import com.joylink.shared.error.BusinessException;
import jakarta.servlet.http.Cookie;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
class OperationsIntegrationTests {
    private static final LocalMailApiServer mailApi =
            new LocalMailApiServer();

    @DynamicPropertySource
    static void mailConfiguration(DynamicPropertyRegistry properties) {
        properties.add("joylink.mail.api-base", mailApi::baseUrl);
        properties.add("joylink.mail.api-key", () -> "local-test-key");
    }

    @AfterAll
    static void closeMailApi() { mailApi.close(); }

    @Autowired OrderStatisticsService statistics;
    @Autowired OrderService orders;
    @Autowired OperationLogService logs;
    @Autowired AccountMapper accounts;
    @Autowired AddressMapper addresses;
    @Autowired CategoryMapper categories;
    @Autowired GameMapper games;
    @MockitoSpyBean RentalOrderMapper orderMapper;
    @MockitoSpyBean OrderStatisticsMapper statisticsMapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired SqlSessionTemplate sqlSession;
    private Account admin;
    private Account customer;

    @BeforeEach void prepareAccounts() {
        customer = account(AccountRole.CUSTOMER);
        admin = account(AccountRole.ADMIN);
    }

    @AfterEach void clearSecurity() {
        jdbc.update("UPDATE account SET role = 'CUSTOMER' WHERE id = ?", admin.getId());
        SecurityContextHolder.clearContext();
    }

    @Test void emptyOrdersProduceZeroIncomeAndCounts() throws Exception {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        as(admin, () -> transaction.execute(status -> {
            // 仅清理一次性测试库中的当前事务视图，测试结束后回滚，保留其他用例的数据。
            for (String table : List.of("mail_attempt", "shipment_notice", "order_item", "rental_order")) {
                jdbc.update("DELETE FROM " + table);
            }
            var result = statistics.getStatistics();
            assertThat(result.orderCount()).isZero();
            assertThat(result.simulatedRentIncome()).isEqualByComparingTo("0.00");
            assertThat(result.games()).isEmpty();
            status.setRollbackOnly();
            return null;
        }));
    }

    @Test void creationPaymentCancellationAndRepeatedRequestsFollowTheThreeStatisticsRules() throws Exception {
        var initial = stats();
        var first = game("原始名称", "0.10", "70.00", 5);
        var second = game("第二款", "0.20", "30.00", 5);
        var request = confirmation(first, second);
        assertDelta(initial, 0, "0.00", 0, first, second);
        var order = as(customer, () -> orders.create(customer.getId(), 0, request));
        as(customer, () -> orders.create(customer.getId(), 0, request));
        assertDelta(initial, 1, "0.00", 0, first, second);
        as(customer, () -> orders.pay(customer.getId(), 0, order.order().id()));
        as(customer, () -> orders.pay(customer.getId(), 0, order.order().id()));
        assertDelta(initial, 1, "0.90", 1, first, second);
        as(customer, () -> orders.cancel(customer.getId(), 0, order.order().id()));
        as(customer, () -> orders.cancel(customer.getId(), 0, order.order().id()));
        assertDelta(initial, 1, "0.00", 0, first, second);
        long unpaid = create(first).order().id();
        as(customer, () -> orders.cancel(customer.getId(), 0, unpaid));
        assertDelta(initial, 2, "0.00", 0, first, second);
        var unavailable = confirmation(game("无库存", "1.00", "1.00", 0));
        assertThatThrownBy(() -> as(customer, () -> orders.create(customer.getId(), 0, unavailable)))
                .isInstanceOf(BusinessException.class);
        assertDelta(initial, 2, "0.00", 0, first, second);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void fulfillmentCompletionAndOverdueKeepOriginalRentContribution(boolean overdue) throws Exception {
        var initial = stats();
        var first = game("完成后保留", "1.01", "20.00", 1);
        var second = game("完整明细", "2.02", "50.00", 1);
        long id = create(first, second).order().id();
        as(customer, () -> orders.pay(customer.getId(), 0, id));
        assertDelta(initial, 1, "9.09", 1, first, second);
        as(admin, () -> orders.ship(admin.getId(), 0, id, new TrackingRequest("S")));
        assertDelta(initial, 1, "9.09", 1, first, second);
        as(customer, () -> orders.receive(customer.getId(), 0, id));
        if (overdue) doReturn(orderMapper.selectById(id).getReturnDueAt().plusSeconds(1)).when(orderMapper).currentTime();
        var returned = as(customer, () -> orders.submitReturn(customer.getId(), 0, id, new TrackingRequest("R")));
        assertThat(returned.order().overdueDays()).isEqualTo(overdue ? 1 : 0);
        assertDelta(initial, 1, "9.09", 1, first, second);
        var completed = as(admin, () -> orders.completeReturn(admin.getId(), 0, id));
        assertThat(completed.order().refundAmount()).isEqualByComparingTo("70.00");
        as(admin, () -> orders.completeReturn(admin.getId(), 0, id));
        as(customer, () -> orders.submitReturn(customer.getId(), 0, id, new TrackingRequest("OTHER")));
        assertDelta(initial, 1, "9.09", 1, first, second);
    }

    @Test void gameCountsUseGameIdentityAndLatestContributingOrderSnapshot() throws Exception {
        var initial = stats();
        var game = game("建单时名称", "0.01", "999.99", 4);
        long first = create(game).order().id();
        as(customer, () -> orders.pay(customer.getId(), 0, first));
        jdbc.update("UPDATE game SET name = '修改后名称', daily_rent = 0.02 WHERE id = ?", game.getId());
        long second = create(game).order().id();
        as(customer, () -> orders.pay(customer.getId(), 0, second));
        assertDelta(initial, 2, "0.09", 2, game);
        assertThat(countFor(stats(), game).gameName()).isEqualTo("修改后名称");
        jdbc.update("UPDATE game SET name = '尚未出租的新名称' WHERE id = ?", game.getId());
        create(game);
        assertThat(countFor(stats(), game).gameName()).isEqualTo("修改后名称");
        as(customer, () -> orders.cancel(customer.getId(), 0, second));
        assertDelta(initial, 3, "0.03", 1, game);
        assertThat(countFor(stats(), game).gameName()).isEqualTo("建单时名称");
    }

    @Test void allThreeStatisticsReadOneRepeatableReadSnapshotDuringConcurrentPayment() throws Exception {
        var game = game("并发付款", "1.00", "10.00", 1);
        long id = create(game).order().id();
        var initial = stats();
        var reachedIncome = new CountDownLatch(1);
        var paymentFinished = new CountDownLatch(1);
        var once = new AtomicBoolean(true);
        doAnswer(call -> {
            if (once.compareAndSet(true, false)) {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
                assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                        .isEqualTo(TransactionDefinition.ISOLATION_REPEATABLE_READ);
                reachedIncome.countDown();
                assertThat(paymentFinished.await(10, TimeUnit.SECONDS)).isTrue();
            }
            return sqlSession.getMapper(OrderStatisticsMapper.class)
                    .sumRentIncome(call.getArgument(0), call.getArgument(1));
        }).when(statisticsMapper).sumRentIncome(any(), any());
        var executor = Executors.newSingleThreadExecutor();
        try {
            var reading = executor.submit(this::stats);
            assertThat(reachedIncome.await(10, TimeUnit.SECONDS)).isTrue();
            as(customer, () -> orders.pay(customer.getId(), 0, id));
            paymentFinished.countDown();
            assertThat(reading.get(10, TimeUnit.SECONDS)).isEqualTo(initial);
            assertDelta(initial, 0, "3.00", 1, game);
        } finally {
            paymentFinished.countDown();
            executor.shutdownNow();
        }
    }

    @Test void administratorCanPageAndFilterLogsWithoutMutationEndpoints() throws Exception {
        long entityId = game("审计查询对象", "1.00", "1.00", 1).getId();
        var time = LocalDateTime.of(2026, 10, 16, 1, 2, 3);
        var transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            for (int i = 0; i < 3; i++) logs.append(new OperationLogEntry(ActorKind.ADMIN, admin.getId(),
                    OperationSource.REQUEST, OperationAction.GAME_UPDATED, EntityType.GAME, entityId,
                    i == 0 ? OperationResult.REJECTED : OperationResult.SUCCESS,
                    JsonNodeFactory.instance.objectNode().put("sequence", i), time));
        });
        var query = new OperationLogQuery();
        query.setAction(OperationAction.GAME_UPDATED);
        query.setEntityType(EntityType.GAME);
        query.setEntityId(entityId);
        query.setPageSize(1);
        var first = as(admin, () -> logs.list(query));
        assertThat(first.total()).isEqualTo(3);
        assertThat(first.list()).hasSize(1);
        assertThat(first.list().get(0).detail().path("sequence").asInt()).isEqualTo(2);
        query.setPage(2);
        assertThat(as(admin, () -> logs.list(query)).list().get(0).detail().path("sequence").asInt()).isEqualTo(1);
        query.setResult(OperationResult.REJECTED);
        query.setPage(1);
        assertThat(as(admin, () -> logs.list(query)).total()).isEqualTo(1);
        mvc.perform(get("/api/admin/operation-logs").session(session(admin)).param("action", "GAME_UPDATED")
                .param("entityType", "GAME").param("entityId", Long.toString(entityId)).param("result", "SUCCESS")
                .param("pageSize", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list[0].entityId").value(Long.toString(entityId)))
                .andExpect(jsonPath("$.data.list[0].actorId").value(admin.getId().toString()))
                .andExpect(jsonPath("$.data.list[0].occurredAt").value("2026-10-16T01:02:03"));
        query.setPageSize(101);
        assertThatThrownBy(() -> as(admin, () -> logs.list(query))).isInstanceOf(ConstraintViolationException.class);
        var csrf = mvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        for (var request : List.of(post("/api/admin/operation-logs"), put("/api/admin/operation-logs"),
                delete("/api/admin/operation-logs"))) {
            mvc.perform(request.session(session(admin)).cookie(new Cookie("XSRF-TOKEN", csrf.getValue()))
                    .header("X-XSRF-TOKEN", csrf.getValue())).andExpect(status().isMethodNotAllowed());
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE entity_type = 'GAME' AND entity_id = ?",
                Long.class, entityId)).isEqualTo(3);
    }

    @Test void statisticsAndLogsRequireAdministratorAndDescribeTheirActualResponseSchema() throws Exception {
        for (String path : List.of("/api/admin/statistics", "/api/admin/operation-logs")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).session(session(customer))).andExpect(status().isForbidden());
            mvc.perform(get(path).session(session(admin))).andExpect(status().isOk());
        }
        assertThatThrownBy(() -> as(customer, statistics::getStatistics)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> as(customer, () -> logs.list(new OperationLogQuery()))).isInstanceOf(AccessDeniedException.class);
        mvc.perform(get("/api/admin/operation-logs").session(session(admin)).param("result", "UNKNOWN"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/operation-logs").session(session(admin)).param("page", "0"))
                .andExpect(status().isBadRequest());
        var response = mvc.perform(get("/api/admin/statistics").session(session(admin))).andReturn().getResponse();
        assertThat(json.readTree(response.getContentAsString()).path("data").path("simulatedRentIncome").isTextual()).isTrue();
        var openapi = json.readTree(mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(openapi.path("paths").path("/admin/statistics").has("get")).isTrue();
        assertThat(openapi.path("paths").path("/admin/operation-logs").has("get")).isTrue();
        assertThat(openapi.path("components").path("schemas").path("OrderStatistics").path("properties")
                .path("simulatedRentIncome").path("type").asText()).isEqualTo("string");
    }

    private OrderStatistics stats() throws Exception { return as(admin, statistics::getStatistics); }

    private void assertDelta(OrderStatistics initial, long count, String income, long gameCount, Game... games) throws Exception {
        var current = stats();
        assertThat(current.orderCount()).isEqualTo(initial.orderCount() + count);
        assertThat(current.simulatedRentIncome()).isEqualByComparingTo(initial.simulatedRentIncome().add(new BigDecimal(income)));
        for (var game : games) {
            var contribution = current.games().stream().filter(item -> item.gameId().equals(game.getId())).findFirst();
            assertThat(contribution.map(GameRentalCount::rentalCount).orElse(0L)).isEqualTo(gameCount);
        }
    }

    private GameRentalCount countFor(OrderStatistics statistics, Game game) {
        return statistics.games().stream().filter(item -> item.gameId().equals(game.getId())).findFirst().orElseThrow();
    }

    private Account account(AccountRole role) {
        var account = new Account();
        account.setUsername("stats_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        account.setNickname("运营查询测试");
        account.setEmail("statistics@example.invalid");
        account.setPasswordHash("not-used-for-session-fixture");
        account.setAuthVersion(0L);
        account.setRole(role);
        accounts.insert(account);
        return account;
    }

    private Game game(String name, String rent, String deposit, int stock) {
        var category = new Category();
        category.setName("运营统计测试分类");
        category.setEnabled(true);
        categories.insert(category);
        var game = new Game();
        game.setCategoryId(category.getId());
        game.setName(name);
        game.setLanguages(List.of("中文"));
        game.setMinPlayers(1);
        game.setMaxPlayers(1);
        game.setDailyRent(new BigDecimal(rent));
        game.setDeposit(new BigDecimal(deposit));
        game.setPublished(true);
        game.setTotalStock(stock);
        game.setOccupiedStock(0);
        games.insert(game);
        return game;
    }

    private CreateOrderRequest confirmation(Game... games) throws Exception {
        var address = new Address();
        address.setCustomerId(customer.getId());
        address.setRecipientName("统计测试收件人");
        address.setPhone("13800138000");
        address.setAddressText("南京市测试街道一号");
        addresses.insert(address);
        var content = new CheckoutRequest(Arrays.stream(games).map(Game::getId).toList(), 3, address.getId());
        var key = UUID.randomUUID();
        as(customer, () -> orders.confirm(customer.getId(), 0, key, content));
        return new CreateOrderRequest(key, content);
    }

    private OrderView create(Game... games) throws Exception {
        var request = confirmation(games);
        return as(customer, () -> orders.create(customer.getId(), 0, request));
    }

    private static <T> T as(Account actor, Callable<T> action) throws Exception {
        var before = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        var principal = new AccountPrincipal(actor);
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try { return action.call(); } finally { SecurityContextHolder.setContext(before); }
    }

    private MockHttpSession session(Account actor) {
        var principal = new AccountPrincipal(actor);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        var session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return session;
    }
}
