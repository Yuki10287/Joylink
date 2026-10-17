package com.joylink.order;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.io.TempDir;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import com.joylink.notification.LocalMailApiServer;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.account.dto.AddressRequest;
import com.joylink.account.dto.RegisterRequest;
import com.joylink.account.entity.Account;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.account.service.AccountService;
import com.joylink.account.service.AddressService;
import com.joylink.catalog.dto.CategoryRequest;
import com.joylink.catalog.dto.CreateGameRequest;
import com.joylink.catalog.dto.StockRequest;
import com.joylink.catalog.service.CatalogService;
import com.joylink.order.dto.CheckoutRequest;
import com.joylink.order.dto.CreateOrderRequest;
import com.joylink.order.dto.OrderView;
import com.joylink.order.dto.TrackingRequest;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.service.OrderService;
import com.joylink.shared.audit.OperationLogEntry;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** 独立库内只通过业务入口构造库存和订单，逐次核对所有游戏的占用一致性。 */
@EnabledIfEnvironmentVariable(named = "JOYLINK_CONSISTENCY_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_inventory_consistency_test")
@SpringBootTest(properties = {
        "spring.config.import=", "joylink.order.expiry-cron=-", "joylink.order.receipt-cron=-",
        "spring.datasource.url=${JOYLINK_CONSISTENCY_TEST_DB_URL}?connectionTimeZone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}",
        "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class InventoryConsistencyIntegrationTests {
    @TempDir static Path coverDirectory;
    private static final LocalMailApiServer mailApi =
            new LocalMailApiServer();

    @DynamicPropertySource
    static void testConfiguration(DynamicPropertyRegistry properties) {
        properties.add("joylink.catalog.cover-directory", () -> coverDirectory.toString());
        properties.add("joylink.mail.api-base", mailApi::baseUrl);
        properties.add("joylink.mail.api-key", () -> "local-test-key");
    }

    @AfterAll
    static void closeMailApi() { mailApi.close(); }

    @Autowired AccountService accounts;
    @Autowired AccountMapper accountMapper;
    @Autowired AddressService addresses;
    @Autowired CatalogService catalog;
    @Autowired OrderService orders;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoSpyBean RentalOrderMapper orderMapper;
    @MockitoSpyBean OperationLogService logs;
    private Account admin;
    private Account customer;

    @BeforeEach
    void prepareAccounts() throws IOException {
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "jpeg",
                coverDirectory.resolve("zelda-tears-of-the-kingdom.jpg").toFile());
        accounts.initializeAdmin(registration("inventory_admin"));
        admin = accountMapper.selectOne(Wrappers.<Account>lambdaQuery().eq(Account::getUsername, "inventory_admin"));
        customer = customer();
        assertInventoryConsistent();
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void allOrderStagesAndRepeatedOperationsKeepEveryGamesCounterConsistent() throws Exception {
        long a = game(2);
        long b = game(2);
        long unused = game(3);
        var request = confirmed(customer, a, b);
        var created = as(customer, () -> orders.create(customer.getId(), 0, request));
        long id = created.order().id();
        assertInventoryConsistent();
        assertThat(as(customer, () -> orders.create(customer.getId(), 0, request))).isEqualTo(created);
        assertInventoryConsistent();

        as(customer, () -> orders.pay(customer.getId(), 0, id));
        assertInventoryConsistent();
        as(admin, () -> orders.ship(admin.getId(), 0, id, new TrackingRequest("SHIP-CONSISTENCY")));
        assertInventoryConsistent();
        as(customer, () -> orders.receive(customer.getId(), 0, id));
        assertInventoryConsistent();
        as(customer, () -> orders.submitReturn(customer.getId(), 0, id, new TrackingRequest("RETURN-CONSISTENCY")));
        assertInventoryConsistent();
        as(admin, () -> catalog.changeStock(admin.getId(), a, new StockRequest(1)));
        assertInventoryConsistent();
        failNextStateLog();
        assertThatThrownBy(() -> as(admin, () -> orders.completeReturn(admin.getId(), 0, id)))
                .isInstanceOf(IllegalStateException.class);
        assertInventoryConsistent();
        assertThat(as(customer, () -> orders.get(customer.getId(), id)).order().status()).isEqualTo(OrderStatus.RETURNING);
        var completed = as(admin, () -> orders.completeReturn(admin.getId(), 0, id));
        assertThat(completed.order().status()).isEqualTo(OrderStatus.COMPLETED);
        assertInventoryConsistent();
        assertThat(as(admin, () -> orders.completeReturn(admin.getId(), 0, id))).isEqualTo(completed);
        assertThat(as(customer, () -> orders.receive(customer.getId(), 0, id))).isEqualTo(completed);
        assertThat(as(customer, () -> orders.submitReturn(customer.getId(), 0, id, new TrackingRequest("REPLAY"))))
                .isEqualTo(completed);
        assertInventoryConsistent();
        assertThat(catalog.getGame(a, true).totalStock()).isEqualTo(1);
        assertThat(catalog.getGame(unused, true).occupiedStock()).isZero();
    }

    @Test
    void partialReservationAndStateLogFailuresLeaveNoUnmatchedOccupations() throws Exception {
        long a = game(2);
        long b = game(0);
        var shortage = confirmed(customer, a, b);
        assertThatThrownBy(() -> as(customer, () -> orders.create(customer.getId(), 0, shortage)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo(ErrorCode.INSUFFICIENT_STOCK));
        assertInventoryConsistent();
        var request = confirmed(customer, a);
        failNextStateLog();
        assertThatThrownBy(() -> as(customer, () -> orders.create(customer.getId(), 0, request)))
                .isInstanceOf(IllegalStateException.class);
        assertInventoryConsistent();
        var created = as(customer, () -> orders.create(customer.getId(), 0, request));
        assertInventoryConsistent();
        as(customer, () -> orders.pay(customer.getId(), 0, created.order().id()));
        failNextStateLog();
        assertThatThrownBy(() -> as(customer, () -> orders.cancel(customer.getId(), 0, created.order().id())))
                .isInstanceOf(IllegalStateException.class);
        assertInventoryConsistent();
        assertThat(as(customer, () -> orders.get(customer.getId(), created.order().id())).order().status())
                .isEqualTo(OrderStatus.PENDING_SHIPMENT);
        as(customer, () -> orders.cancel(customer.getId(), 0, created.order().id()));
        assertInventoryConsistent();
    }

    @Test
    void unpaidPaidAndExpiredCancellationsReleaseOnlyTheirOwnOrderOnce() throws Exception {
        long game = game(4);
        var unpaidRequest = confirmed(customer, game);
        var unpaid = as(customer, () -> orders.create(customer.getId(), 0, unpaidRequest));
        var paid = create(customer, game);
        as(customer, () -> orders.pay(customer.getId(), 0, paid.order().id()));
        assertInventoryConsistent();
        var cancelled = as(customer, () -> orders.cancel(customer.getId(), 0, unpaid.order().id()));
        assertThat(cancelled.order().refundResult()).isNull();
        assertInventoryConsistent();
        assertThat(as(customer, () -> orders.create(customer.getId(), 0, unpaidRequest))).isEqualTo(cancelled);
        as(customer, () -> orders.cancel(customer.getId(), 0, unpaid.order().id()));
        as(customer, () -> orders.cancel(customer.getId(), 0, paid.order().id()));
        assertInventoryConsistent();

        // 仅替换判定时间；订单、快照和库存仍由正常建单事务产生。
        var earlier = jdbc.queryForObject("SELECT CURRENT_TIMESTAMP(6)", LocalDateTime.class).minusMinutes(6);
        doReturn(earlier).when(orderMapper).currentTime();
        var expired = create(customer, game);
        reset(orderMapper);
        assertInventoryConsistent();
        orders.cancelExpiredOrders();
        assertInventoryConsistent();
        assertThat(as(customer, () -> orders.get(customer.getId(), expired.order().id())).order().status())
                .isEqualTo(OrderStatus.CANCELLED);
        orders.cancelExpiredOrders();
        assertInventoryConsistent();
    }

    @Test
    void competingCustomersAndDuplicateConfirmationsKeepGlobalOccupationsConsistent() throws Exception {
        long a = game(1);
        long b = game(2);
        var other = customer();
        var first = confirmed(customer, a, b);
        var second = confirmed(other, a, b);
        var results = race(
                () -> as(customer, () -> orders.create(customer.getId(), 0, first)),
                () -> as(other, () -> orders.create(other.getId(), 0, second)));
        assertThat(results.stream().filter(OrderView.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(BusinessException.class::isInstance).map(BusinessException.class::cast))
                .extracting(BusinessException::getCode).containsExactly(ErrorCode.INSUFFICIENT_STOCK);
        assertInventoryConsistent();

        long c = game(2);
        var duplicate = confirmed(customer, c);
        var repeated = race(
                () -> as(customer, () -> orders.create(customer.getId(), 0, duplicate)),
                () -> as(customer, () -> orders.create(customer.getId(), 0, duplicate)));
        assertThat(repeated.get(0)).isInstanceOf(OrderView.class).isEqualTo(repeated.get(1));
        assertInventoryConsistent();
        long id = ((OrderView) repeated.get(0)).order().id();
        race(() -> as(customer, () -> orders.cancel(customer.getId(), 0, id)),
                () -> as(customer, () -> orders.cancel(customer.getId(), 0, id)));
        assertInventoryConsistent();
    }

    @Test
    void consistencyReadKeepsOneSnapshotWhenAnOrderCommitsBetweenQueries() throws Exception {
        long game = game(1);
        var request = confirmed(customer, game);
        var executor = Executors.newSingleThreadExecutor();
        try {
            snapshot().executeWithoutResult(status -> {
                var counters = counters();
                try {
                    executor.submit(() -> as(customer, () -> orders.create(customer.getId(), 0, request)))
                            .get(20, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new AssertionError("并发建单未完成", exception);
                }
                assertMatchingCounters(counters, activeItems());
            });
        } finally {
            executor.shutdownNow();
        }
        assertInventoryConsistent();
        assertThat(catalog.getGame(game, true).occupiedStock()).isEqualTo(1);
    }

    private void assertInventoryConsistent() {
        snapshot().executeWithoutResult(status -> assertMatchingCounters(counters(), activeItems()));
    }

    private TransactionTemplate snapshot() {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setReadOnly(true);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        return transaction;
    }

    private List<StockCounter> counters() {
        return jdbc.query("SELECT id, total_stock, occupied_stock FROM game ORDER BY id",
                (rs, index) -> new StockCounter(rs.getLong("id"), rs.getInt("total_stock"), rs.getInt("occupied_stock")));
    }

    private Map<Long, Long> activeItems() {
        return jdbc.query("""
                SELECT i.game_id, COUNT(*) AS quantity FROM order_item i
                JOIN rental_order o ON o.id = i.order_id
                WHERE o.status IN ('PENDING_PAYMENT', 'PENDING_SHIPMENT', 'SHIPPED', 'RENTING', 'RETURNING')
                GROUP BY i.game_id
                """, (rs, index) -> Map.entry(rs.getLong("game_id"), rs.getLong("quantity")))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private void assertMatchingCounters(List<StockCounter> counters, Map<Long, Long> items) {
        for (var game : counters) {
            assertThat((long) game.occupied()).as("游戏 %s 的库存占用与有效订单明细一致", game.id())
                    .isEqualTo(items.getOrDefault(game.id(), 0L));
            assertThat(game.occupied()).isBetween(0, game.total());
        }
    }

    private record StockCounter(long id, int total, int occupied) {}

    private Account customer() {
        var profile = accounts.register(registration("stock_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20)));
        return accountMapper.selectById(profile.id());
    }

    private RegisterRequest registration(String username) {
        var request = new RegisterRequest();
        request.setUsername(username);
        request.setPassword("Inventory_Test9!");
        request.setEmail("inventory@example.invalid");
        return request;
    }

    private long game(int stock) throws Exception {
        return as(admin, () -> {
            var category = catalog.createCategory(admin.getId(), new CategoryRequest("库存一致性分类", true));
            var request = new CreateGameRequest();
            request.setCategoryId(category.id());
            request.setName("库存一致性游戏");
            request.setCoverUrl("/api/media/covers/zelda-tears-of-the-kingdom.jpg");
            request.setDescription("用于库存一致性测试的游戏简介。");
            request.setLanguages(List.of("中文"));
            request.setMinPlayers(1);
            request.setMaxPlayers(1);
            request.setDailyRent(new BigDecimal("2.00"));
            request.setDeposit(new BigDecimal("30.00"));
            request.setPublished(true);
            request.setTotalStock(stock);
            return catalog.createGame(admin.getId(), request).id();
        });
    }

    private CreateOrderRequest confirmed(Account owner, Long... gameIds) throws Exception {
        return as(owner, () -> {
            var address = new AddressRequest();
            address.setRecipientName("库存核对收件人");
            address.setPhone("13800138000");
            address.setAddressText("南京市测试街道一号");
            var content = new CheckoutRequest(List.of(gameIds), 3, addresses.create(owner.getId(), 0, address).getId());
            var key = UUID.randomUUID();
            orders.confirm(owner.getId(), 0, key, content);
            return new CreateOrderRequest(key, content);
        });
    }

    private OrderView create(Account owner, Long... gameIds) throws Exception {
        var request = confirmed(owner, gameIds);
        return as(owner, () -> orders.create(owner.getId(), 0, request));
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

    private static <T> T as(Account account, Callable<T> action) throws Exception {
        var before = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        var principal = new AccountPrincipal(account);
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try { return action.call(); } finally { SecurityContextHolder.setContext(before); }
    }

    private List<Object> race(Callable<?> first, Callable<?> second) throws Exception {
        var ready = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var tasks = List.of(first, second).stream().map(action -> executor.submit(() -> {
                ready.await(10, TimeUnit.SECONDS);
                try { return action.call(); } catch (BusinessException exception) { return exception; }
            })).toList();
            var results = new ArrayList<Object>();
            for (var result : tasks) results.add(result.get(20, TimeUnit.SECONDS));
            return results;
        } finally { executor.shutdownNow(); }
    }
}
