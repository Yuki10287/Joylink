package com.joylink.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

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
import com.joylink.order.dto.CheckoutRequest;
import com.joylink.order.dto.CreateOrderRequest;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.service.OrderService;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.annotation.DirtiesContext;

@EnabledIfEnvironmentVariable(named = "JOYLINK_PERSISTENCE_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_persistence_test")
@SpringBootTest(properties = {
        "spring.config.import=", "joylink.order.expiry-cron=* * * * * *", "joylink.order.receipt-cron=* * * * * *",
        "spring.datasource.url=${JOYLINK_PERSISTENCE_TEST_DB_URL}?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&useAffectedRows=false&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}",
        "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
@DirtiesContext
class OrderDeadlineSchedulingTests {
    @Autowired OrderService service;
    @Autowired AccountMapper accounts;
    @Autowired AddressMapper addresses;
    @Autowired CategoryMapper categories;
    @Autowired GameMapper games;
    @Autowired RentalOrderMapper orders;
    @Autowired JdbcTemplate jdbc;

    @Test
    void scheduledTaskCancelsExpiredOrderWithoutAnyCustomerRequest() {
        long id = createOrder();
        var game = games.selectById(jdbc.queryForObject("SELECT game_id FROM order_item WHERE order_id = ?", Long.class, id));
        jdbc.update("UPDATE rental_order SET created_at = UTC_TIMESTAMP(6) - INTERVAL 6 MINUTE, payment_due_at = UTC_TIMESTAMP(6) - INTERVAL 1 MINUTE WHERE id = ?", id);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(games.selectById(game.getId()).getOccupiedStock()).isZero();
        });
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM operation_log
                WHERE entity_id = ? AND action = 'ORDER_STATE_CHANGED'
                  AND actor_kind = 'SYSTEM' AND source = 'SCHEDULER'
                """, Long.class, id)).isEqualTo(1);
    }
    @Test
    void scheduledReceiptStartsRentAtOriginalDeadlineWithoutCustomerOnline() {
        long id = createOrder();
        jdbc.update("""
                UPDATE rental_order SET status = 'SHIPPED', payment_result = 'SUCCESS', shipping_tracking = 'S',
                  created_at = UTC_TIMESTAMP(6) - INTERVAL 75 HOUR,
                  payment_due_at = UTC_TIMESTAMP(6) - INTERVAL 75 HOUR + INTERVAL 5 MINUTE,
                  paid_at = UTC_TIMESTAMP(6) - INTERVAL 75 HOUR + INTERVAL 1 MINUTE,
                  shipped_at = UTC_TIMESTAMP(6) - INTERVAL 74 HOUR,
                  auto_receive_at = UTC_TIMESTAMP(6) - INTERVAL 2 HOUR WHERE id = ?
                """, id);
        var due = orders.selectById(id).getAutoReceiveAt();
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            var order = orders.selectById(id);
            assertThat(order.getStatus()).isEqualTo(OrderStatus.RENTING);
            assertThat(order.getReceivedAt()).isEqualTo(due);
            assertThat(order.getReturnDueAt()).isEqualTo(due.plusDays(3));
        });
    }

    private long createOrder() {
        var customer = new Account();
        customer.setUsername("timer_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        customer.setNickname("到期测试");
        customer.setEmail("timer@example.invalid");
        customer.setPasswordHash("unused-test-password");
        customer.setAuthVersion(0L);
        customer.setRole(AccountRole.CUSTOMER);
        accounts.insert(customer);
        var address = new Address();
        address.setCustomerId(customer.getId());
        address.setRecipientName("定时任务测试");
        address.setPhone("13800138000");
        address.setAddressText("测试地址");
        addresses.insert(address);
        var category = new Category();
        category.setName("定时测试分类");
        category.setEnabled(true);
        categories.insert(category);
        var game = new Game();
        game.setCategoryId(category.getId());
        game.setName("定时测试游戏");
        game.setLanguages(List.of("中文"));
        game.setMinPlayers(1);
        game.setMaxPlayers(1);
        game.setDailyRent(new BigDecimal("2.00"));
        game.setDeposit(new BigDecimal("30.00"));
        game.setPublished(true);
        game.setTotalStock(1);
        game.setOccupiedStock(0);
        games.insert(game);
        var principal = new AccountPrincipal(customer);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        long id;
        try {
            var key = UUID.randomUUID();
            var content = new CheckoutRequest(List.of(game.getId()), 3, address.getId());
            service.confirm(customer.getId(), 0, key, content);
            id = service.create(customer.getId(), 0, new CreateOrderRequest(key, content)).order().id();
        } finally {
            SecurityContextHolder.clearContext();
        }
        return id;
    }
}
