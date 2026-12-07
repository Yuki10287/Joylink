package com.joylink.order;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.joylink.order.service.CartService;
import com.joylink.order.service.OrderService;
import com.joylink.shared.audit.OperationLogEntry;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.config.MockMvcContextConfiguration;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import jakarta.servlet.http.Cookie;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionTemplate;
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
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "JOYLINK_PERSISTENCE_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_persistence_test")
@SpringBootTest(properties = {
        "spring.config.import=", "joylink.order.expiry-cron=-",
        "spring.datasource.url=${JOYLINK_PERSISTENCE_TEST_DB_URL}?connectionTimeZone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}",
        "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(MockMvcContextConfiguration.class)
class OrderIntegrationTests {
    @Autowired OrderService service;
    @Autowired CartService cart;
    @Autowired OrderDeadlineTask task;
    @Autowired AccountMapper accounts;
    @Autowired AddressMapper addresses;
    @Autowired CategoryMapper categories;
    @MockitoSpyBean GameMapper games;
    @MockitoSpyBean RentalOrderMapper orders;
    @MockitoSpyBean OperationLogService logs;
    @Autowired CheckoutConfirmationMapper confirmations;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired SqlSessionTemplate sql;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void cartDoesNotReserveAndSupportsAnyIntegerRentalDaysAndUnavailableItems() throws Exception {
        var customer = customer();
        var game = game(2);
        assertThat(as(customer, () -> cart.get(customer.getId())).rentalDays()).isNull();
        as(customer, () -> cart.add(customer.getId(), 0, game.getId()));
        as(customer, () -> cart.add(customer.getId(), 0, game.getId()));
        var view = as(customer, () -> cart.changeRentalDays(customer.getId(), 0, new RentalDaysRequest(4)));
        assertThat(view.items()).hasSize(1);
        assertThat(view.rentAmount()).isEqualByComparingTo("8.00");
        assertThat(view.totalAmount()).isEqualByComparingTo("38.00");
        assertStock(game, 0);
        jdbc.update("UPDATE game SET published = FALSE WHERE id = ?", game.getId());
        assertThat(as(customer, () -> cart.get(customer.getId())).items().get(0).rentable()).isFalse();
        assertThat(as(customer, () -> cart.remove(customer.getId(), 0, game.getId())).items()).isEmpty();
        assertCode(() -> as(customer, () -> cart.add(customer.getId(), 0, game.getId())), ErrorCode.GAME_NOT_RENTABLE);
        for (int days : List.of(3, 4, 15, 30)) {
            assertThat(as(customer, () -> cart.changeRentalDays(customer.getId(), 0, new RentalDaysRequest(days)))
                    .rentalDays()).isEqualTo(days);
        }
        for (Integer days : Arrays.asList(null, 2, 31)) {
            assertThatThrownBy(() -> as(customer, () -> cart.changeRentalDays(customer.getId(), 0, new RentalDaysRequest(days))))
                    .isInstanceOf(ConstraintViolationException.class);
        }
    }

    @Test
    void checkoutRegistrationOnlyBindsContentAndCompetingRegistrationUsesOneBinding() throws Exception {
        var customer = customer();
        var a = game(3);
        var b = game(3);
        long address = address(customer);
        UUID key = UUID.randomUUID();
        var request = new CheckoutRequest(List.of(b.getId(), a.getId()), 4, address);
        var results = race(customer, () -> service.confirm(customer.getId(), 0, key, request),
                () -> service.confirm(customer.getId(), 0, key, request));
        assertThat(results).allSatisfy(result -> assertThat(result).isInstanceOf(ConfirmationView.class));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM checkout_confirmation WHERE customer_id = ?", Long.class,
                customer.getId())).isEqualTo(1);
        assertThat(orderCount(customer)).isZero();
        assertStock(a, 0);
        var normalized = as(customer, () -> service.confirm(customer.getId(), 0, key,
                new CheckoutRequest(List.of(a.getId(), b.getId()), 4, address)));
        assertThat(normalized.content().gameIds()).containsExactly(a.getId(), b.getId());
        assertCode(() -> as(customer, () -> service.confirm(customer.getId(), 0, key,
                new CheckoutRequest(List.of(a.getId()), 4, address))), ErrorCode.CONFIRMATION_CONTENT_MISMATCH);
    }

    @Test
    void concurrentChangedConfirmationContentHasExactlyOneWinner() throws Exception {
        var customer = customer();
        var game = game(2);
        var key = UUID.randomUUID();
        long address = address(customer);
        var results = race(customer,
                () -> service.confirm(customer.getId(), 0, key, new CheckoutRequest(List.of(game.getId()), 3, address)),
                () -> service.confirm(customer.getId(), 0, key, new CheckoutRequest(List.of(game.getId()), 4, address)));
        assertThat(results.stream().filter(ConfirmationView.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(BusinessException.class::isInstance)
                .map(BusinessException.class::cast).map(BusinessException::getCode))
                .containsExactly(ErrorCode.CONFIRMATION_CONTENT_MISMATCH);
    }

    @Test
    void creationUsesBoundContentAndFreezesPricesAddressAndFiveMinuteDeadline() throws Exception {
        var customer = customer();
        var a = game(3);
        var b = game(3);
        jdbc.update("UPDATE game SET daily_rent = 3, deposit = 40 WHERE id = ?", b.getId());
        var request = confirmed(customer, 6, a, b);
        as(customer, () -> cart.add(customer.getId(), 0, game(3).getId()));
        as(customer, () -> cart.changeRentalDays(customer.getId(), 0, new RentalDaysRequest(30)));
        var created = as(customer, () -> service.create(customer.getId(), 0, request));
        assertThat(created.items()).hasSize(2);
        assertThat(created.order().rentalDays()).isEqualTo(6);
        assertThat(created.order().rentAmount()).isEqualByComparingTo("30.00");
        assertThat(created.order().depositAmount()).isEqualByComparingTo("70.00");
        assertThat(created.order().totalAmount()).isEqualByComparingTo("100.00");
        assertThat(created.order().paymentDueAt()).isEqualTo(created.order().createdAt().plusMinutes(5));
        assertThat(created.recipientName()).isEqualTo("订单收件人");
        assertStock(a, 1);
        assertStock(b, 1);
        jdbc.update("UPDATE game SET daily_rent = 100, deposit = 500, published = FALSE WHERE id IN (?, ?)", a.getId(), b.getId());
        jdbc.update("UPDATE category SET enabled = FALSE WHERE id = ?", a.getCategoryId());
        addresses.deleteById(request.content().addressId());
        var replay = as(customer, () -> service.create(customer.getId(), 0, request));
        assertThat(replay).isEqualTo(created);
        var paid = as(customer, () -> service.pay(customer.getId(), 0, created.order().id()));
        assertThat(paid.order().totalAmount()).isEqualByComparingTo("100.00");
        assertThat(paid.order().status()).isEqualTo(OrderStatus.PENDING_SHIPMENT);
        assertStock(a, 1);
        assertStock(b, 1);
        assertThat(stateLogCount(created.order().id())).isEqualTo(2);
    }

    @Test
    void invalidContentAndForeignAddressCannotCreateOrReserve() throws Exception {
        var customer = customer();
        var game = game(2);
        long ownAddress = address(customer);
        for (CheckoutRequest invalid : List.of(
                new CheckoutRequest(List.of(), 3, ownAddress),
                new CheckoutRequest(List.of(game.getId()), null, ownAddress),
                new CheckoutRequest(List.of(game.getId()), 2, ownAddress),
                new CheckoutRequest(List.of(game.getId()), 31, ownAddress))) {
            assertThatThrownBy(() -> as(customer, () -> service.confirm(customer.getId(), 0, UUID.randomUUID(), invalid)))
                    .isInstanceOf(ConstraintViolationException.class);
        }
        assertCode(() -> as(customer, () -> service.confirm(customer.getId(), 0, UUID.randomUUID(),
                new CheckoutRequest(List.of(game.getId(), game.getId()), 3, ownAddress))), ErrorCode.INVALID_REQUEST);
        var key = UUID.randomUUID();
        var content = new CheckoutRequest(List.of(game.getId()), 3, address(customer()));
        as(customer, () -> service.confirm(customer.getId(), 0, key, content));
        assertCode(() -> as(customer, () -> service.create(customer.getId(), 0, new CreateOrderRequest(key, content))),
                ErrorCode.RESOURCE_NOT_FOUND);
        assertStock(game, 0);
        assertThat(orderCount(customer)).isZero();
    }

    @Test
    void secondItemShortageRollsBackFirstReservationButKeepsConfirmation() throws Exception {
        var customer = customer();
        var a = game(2);
        var b = game(0);
        var request = confirmed(customer, 3, a, b);
        assertCode(() -> as(customer, () -> service.create(customer.getId(), 0, request)), ErrorCode.INSUFFICIENT_STOCK);
        assertStock(a, 0);
        assertStock(b, 0);
        assertThat(orderCount(customer)).isZero();
        assertThat(as(customer, () -> service.getConfirmation(customer.getId(), request.confirmationKey())).orderId()).isNull();
        assertCode(() -> as(customer, () -> service.create(customer.getId(), 0,
                new CreateOrderRequest(request.confirmationKey(), new CheckoutRequest(List.of(a.getId()), 3, request.content().addressId())))),
                ErrorCode.CONFIRMATION_CONTENT_MISMATCH);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE actor_id = ? AND action = 'ORDER_CREATE' AND result = 'REJECTED'",
                Long.class, customer.getId())).isEqualTo(2);
        jdbc.update("UPDATE game SET total_stock = 1 WHERE id = ?", b.getId());
        as(customer, () -> service.create(customer.getId(), 0, request));
        assertStock(a, 1);
        assertStock(b, 1);
    }

    @Test
    void concurrentSameConfirmationCreatesOneOrderWhileNewKeyCreatesAnother() throws Exception {
        var customer = customer();
        var game = game(3);
        var request = confirmed(customer, 3, game);
        var results = race(customer, () -> service.create(customer.getId(), 0, request),
                () -> service.create(customer.getId(), 0, request));
        assertThat(results).allSatisfy(result -> assertThat(result).isInstanceOf(OrderView.class));
        assertThat(((OrderView) results.get(0)).order().id()).isEqualTo(((OrderView) results.get(1)).order().id());
        assertThat(orderCount(customer)).isEqualTo(1);
        assertStock(game, 1);
        as(customer, () -> service.create(customer.getId(), 0, confirmed(customer, 3, game)));
        assertThat(orderCount(customer)).isEqualTo(2);
        assertStock(game, 2);
    }

    @Test
    void concurrentCustomersCompeteForLastStockWithoutOverselling() throws Exception {
        var first = customer();
        var second = customer();
        var game = game(1);
        var a = confirmed(first, 3, game);
        var b = confirmed(second, 3, game);
        var results = race(first, () -> service.create(first.getId(), 0, a),
                () -> as(second, () -> service.create(second.getId(), 0, b)));
        assertThat(results.stream().filter(OrderView.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(BusinessException.class::isInstance)
                .map(BusinessException.class::cast).map(BusinessException::getCode)).containsExactly(ErrorCode.INSUFFICIENT_STOCK);
        assertStock(game, 1);
        assertThat(orderCount(first) + orderCount(second)).isEqualTo(1);
    }

    @Test
    void unpaidCancellationAndReplayReleaseExactlyOnceAndDoNotRefund() throws Exception {
        var customer = customer();
        var game = game(2);
        var request = confirmed(customer, 3, game);
        var created = as(customer, () -> service.create(customer.getId(), 0, request));
        long id = created.order().id();
        var cancelled = as(customer, () -> service.cancel(customer.getId(), 0, id));
        assertThat(cancelled.order().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelled.order().paymentResult()).isNull();
        assertThat(cancelled.order().refundAmount()).isNull();
        assertThat(as(customer, () -> service.cancel(customer.getId(), 0, id))).isEqualTo(cancelled);
        assertThat(as(customer, () -> service.create(customer.getId(), 0, request))).isEqualTo(cancelled);
        assertCode(() -> as(customer, () -> service.pay(customer.getId(), 0, id)), ErrorCode.ORDER_STATE_CONFLICT);
        assertStock(game, 0);
        assertThat(stateLogCount(id)).isEqualTo(2);
    }

    @Test
    void paidCancellationRefundsOriginalTotalAndPaymentReplayRetainsBothResults() throws Exception {
        var customer = customer();
        var game = game(1);
        long id = create(customer, game).order().id();
        var paid = as(customer, () -> service.pay(customer.getId(), 0, id));
        assertThat(as(customer, () -> service.pay(customer.getId(), 0, id))).isEqualTo(paid);
        jdbc.update("UPDATE game SET daily_rent = 100, deposit = 1000 WHERE id = ?", game.getId());
        var cancelled = as(customer, () -> service.cancel(customer.getId(), 0, id));
        assertThat(cancelled.order().refundAmount()).isEqualByComparingTo("36.00");
        assertThat(cancelled.order().refundResult()).isEqualTo(RefundResult.SUCCESS);
        assertThat(cancelled.order().refundedAt()).isEqualTo(cancelled.order().cancelledAt());
        assertThat(cancelled.order().paidAt()).isEqualTo(paid.order().paidAt());
        assertThat(as(customer, () -> service.pay(customer.getId(), 0, id))).isEqualTo(cancelled);
        assertThat(as(customer, () -> service.cancel(customer.getId(), 0, id))).isEqualTo(cancelled);
        assertStock(game, 0);
        assertThat(stateLogCount(id)).isEqualTo(3);
    }

    @Test
    void atDeadlinePaymentCommitsCancellationBeforeReturningConflict() throws Exception {
        var customer = customer();
        var game = game(1);
        long id = create(customer, game).order().id();
        expire(id);
        write(post("/api/orders/" + id + "/payment").session(session(customer)), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_DEADLINE_PASSED"));
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertStock(game, 0);
        assertThat(stateLogCount(id)).isEqualTo(2);
        task.cancelExpiredOrders();
        assertThat(stateLogCount(id)).isEqualTo(2);
    }

    @Test
    void exactDeadlineUsesStrictComparisonAndSuccessfulPaymentReplaysAfterDeadline() throws Exception {
        var customer = customer();
        var game = game(2);
        long id = create(customer, game).order().id();
        var deadline = orders.selectById(id).getPaymentDueAt();
        doReturn(deadline).when(orders).currentTime();
        var expired = as(customer, () -> service.pay(customer.getId(), 0, id));
        assertThat(expired.order().cancelReason()).isEqualTo(CancelReason.PAYMENT_TIMEOUT);
        assertStock(game, 0);
        reset(orders);
        long paidId = create(customer, game).order().id();
        var before = orders.selectById(paidId).getPaymentDueAt().minusNanos(1000);
        doReturn(before).when(orders).currentTime();
        var paid = as(customer, () -> service.pay(customer.getId(), 0, paidId));
        doReturn(before.plusDays(1)).when(orders).currentTime();
        assertThat(as(customer, () -> service.pay(customer.getId(), 0, paidId))).isEqualTo(paid);
        task.cancelExpiredOrders();
        assertThat(orders.selectById(paidId).getStatus()).isEqualTo(OrderStatus.PENDING_SHIPMENT);
        assertStock(game, 1);
    }

    @Test
    void schedulerCancelsOnlyExpiredUnpaidOrdersAndKeepsFirstCancellation() throws Exception {
        var customer = customer();
        var game = game(3);
        long expired = create(customer, game).order().id();
        long fresh = create(customer, game).order().id();
        long paid = create(customer, game).order().id();
        as(customer, () -> service.pay(customer.getId(), 0, paid));
        expire(expired);
        task.cancelExpiredOrders();
        var cancellation = orders.selectById(expired).getCancelledAt();
        task.cancelExpiredOrders();
        assertThat(orders.selectById(expired).getCancelledAt()).isEqualTo(cancellation);
        assertThat(orders.selectById(fresh).getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(orders.selectById(paid).getStatus()).isEqualTo(OrderStatus.PENDING_SHIPMENT);
        assertStock(game, 2);
    }

    @Test
    void concurrentPaymentsAndCancellationsHaveOnlyOneInventoryReleaseAndRefund() throws Exception {
        var customer = customer();
        var game = game(1);
        long id = create(customer, game).order().id();
        race(customer, () -> service.pay(customer.getId(), 0, id), () -> service.cancel(customer.getId(), 0, id));
        var result = orders.selectById(id);
        assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        if (result.getPaidAt() == null) {
            assertThat(result.getRefundAmount()).isNull();
            assertThat(stateLogCount(id)).isEqualTo(2);
        } else {
            assertThat(result.getRefundAmount()).isEqualByComparingTo("36.00");
            assertThat(stateLogCount(id)).isEqualTo(3);
        }
        race(customer, () -> service.cancel(customer.getId(), 0, id), () -> service.cancel(customer.getId(), 0, id));
        assertStock(game, 0);
    }

    @Test
    void logFailureRollsBackCreationPaymentAndCancellation() throws Exception {
        var customer = customer();
        var game = game(1);
        var request = confirmed(customer, 3, game);
        failNextStateLog();
        assertThatThrownBy(() -> as(customer, () -> service.create(customer.getId(), 0, request)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(orderCount(customer)).isZero();
        assertStock(game, 0);
        long id = as(customer, () -> service.create(customer.getId(), 0, request)).order().id();
        failNextStateLog();
        assertThatThrownBy(() -> as(customer, () -> service.pay(customer.getId(), 0, id))).isInstanceOf(IllegalStateException.class);
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertStock(game, 1);
        as(customer, () -> service.pay(customer.getId(), 0, id));
        failNextStateLog();
        assertThatThrownBy(() -> as(customer, () -> service.cancel(customer.getId(), 0, id))).isInstanceOf(IllegalStateException.class);
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.PENDING_SHIPMENT);
        assertThat(orders.selectById(id).getRefundAmount()).isNull();
        assertStock(game, 1);
        assertThat(stateLogCount(id)).isEqualTo(2);
    }

    @Test
    void releaseFailureRollsBackStateRefundAndAllEarlierReleases() throws Exception {
        var customer = customer();
        var a = game(1);
        var b = game(1);
        long id = create(customer, a, b).order().id();
        as(customer, () -> service.pay(customer.getId(), 0, id));
        jdbc.update("UPDATE game SET occupied_stock = 0 WHERE id = ?", b.getId());
        try {
            assertThatThrownBy(() -> as(customer, () -> service.cancel(customer.getId(), 0, id)))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.PENDING_SHIPMENT);
            assertThat(orders.selectById(id).getRefundAmount()).isNull();
            assertStock(a, 1);
            assertThat(stateLogCount(id)).isEqualTo(2);
        } finally {
            jdbc.update("UPDATE game SET occupied_stock = 1 WHERE id = ?", b.getId());
        }
    }

    @Test
    void ownershipRolesCsrfPaginationAndJsonContractAreEnforced() throws Exception {
        var customer = customer();
        var other = customer();
        var game = game(3);
        long id = create(customer, game).order().id();
        var session = session(customer);
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders/" + id).session(session(other))).andExpect(status().isNotFound());
        write(post("/api/orders/" + id + "/cancellation").session(session(other)), null).andExpect(status().isNotFound());
        mvc.perform(post("/api/orders/" + id + "/payment").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/orders/" + id).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(Long.toString(id)))
                .andExpect(jsonPath("$.data.totalAmount").value("36.00"))
                .andExpect(jsonPath("$.data.createdAt").value(org.hamcrest.Matchers.matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,6})?")))
                .andExpect(jsonPath("$.data.items[0].gameId").value(game.getId().toString()));
        create(customer, game);
        mvc.perform(get("/api/orders?page=1&pageSize=1&status=PENDING_PAYMENT").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list.length()").value(1));
        mvc.perform(get("/api/orders?pageSize=0").session(session)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/orders?status=unknown").session(session)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/orders").session(session)).andExpect(status().isForbidden());
        var admin = customer();
        admin.setRole(AccountRole.ADMIN);
        accounts.updateById(admin);
        try {
            mvc.perform(get("/api/admin/orders/" + id).session(session(admin))).andExpect(status().isOk());
            write(post("/api/orders/" + id + "/cancellation").session(session(admin)), null).andExpect(status().isForbidden());
            assertThatThrownBy(() -> as(admin, () -> service.cancel(customer.getId(), 0, id))).isInstanceOf(AccessDeniedException.class);
        } finally {
            admin.setRole(AccountRole.CUSTOMER);
            accounts.updateById(admin);
        }
        assertStock(game, 2);
    }

    @Test
    void httpAcceptsConfirmationAndOrderAndRejectsFractionalRentalDays() throws Exception {
        var customer = customer();
        var game = game(2);
        var session = session(customer);
        var key = UUID.randomUUID();
        var content = Map.of("gameIds", List.of(game.getId().toString()), "rentalDays", 4, "addressId", Long.toString(address(customer)));
        write(put("/api/checkout-confirmations/" + key).session(session), content).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.gameIds[0]").value(game.getId().toString()));
        write(post("/api/orders").session(session), Map.of("confirmationKey", key, "content", content))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.rentAmount").value("8.00"));
        var invalid = new HashMap<String, Object>(content);
        invalid.put("rentalDays", 3.5);
        write(put("/api/checkout-confirmations/" + UUID.randomUUID()).session(session), invalid)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        invalid.remove("rentalDays");
        write(put("/api/checkout-confirmations/" + UUID.randomUUID()).session(session), invalid)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(orderCount(customer)).isEqualTo(1);
        assertStock(game, 1);
    }

    @Test
    void passwordChangePreventsStaleSessionFromCreatingPayingCancellingOrEditingCart() throws Exception {
        var customer = customer();
        var game = game(2);
        long id = create(customer, game).order().id();
        var request = confirmed(customer, 3, game);
        jdbc.update("UPDATE account SET auth_version = auth_version + 1 WHERE id = ?", customer.getId());
        assertCode(() -> as(customer, () -> service.create(customer.getId(), 0, request)), ErrorCode.AUTHENTICATION_REQUIRED);
        assertCode(() -> as(customer, () -> service.pay(customer.getId(), 0, id)), ErrorCode.AUTHENTICATION_REQUIRED);
        assertCode(() -> as(customer, () -> service.cancel(customer.getId(), 0, id)), ErrorCode.AUTHENTICATION_REQUIRED);
        assertCode(() -> as(customer, () -> cart.add(customer.getId(), 0, game.getId())), ErrorCode.AUTHENTICATION_REQUIRED);
        assertThat(orderCount(customer)).isEqualTo(1);
        assertStock(game, 1);
    }


    @Test
    void categoryMoveRetriesWholeCreationAndKeepsOneReservation() throws Exception {
        var customer = customer();
        var a = game(1);
        var b = game(1);
        var target = game(1);
        var request = confirmed(customer, 3, a, b);
        var observed = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var once = new AtomicBoolean(true);
        var realGames = sql.getConfiguration().getMapper(GameMapper.class, sql);
        doAnswer(call -> {
            var result = realGames.selectByIds(call.getArgument(0));
            if (once.compareAndSet(true, false)) {
                observed.countDown();
                if (!resume.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Category-move test timed out");
            }
            return result;
        }).when(games).selectByIds(request.content().gameIds());
        var executor = Executors.newSingleThreadExecutor();
        try {
            var pending = executor.submit(() -> as(customer, () -> service.create(customer.getId(), 0, request)));
            assertThat(observed.await(10, TimeUnit.SECONDS)).isTrue();
            jdbc.update("UPDATE game SET category_id = ? WHERE id = ?", target.getCategoryId(), b.getId());
            resume.countDown();
            var result = pending.get(10, TimeUnit.SECONDS);
            assertThat(result.items()).hasSize(2);
            assertStock(a, 1);
            assertStock(b, 1);
            verify(games, times(2)).selectByIds(request.content().gameIds());
            assertThat(stateLogCount(result.order().id())).isEqualTo(1);
        } finally {
            resume.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void lockTimeoutRollsBackAndRetriesTheCompleteOrderOperation() throws Exception {
        var customer = customer();
        var a = game(1);
        var b = game(1);
        var request = confirmed(customer, 3, a, b);
        var realGames = sql.getConfiguration().getMapper(GameMapper.class, sql);
        var once = new AtomicBoolean(true);
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var executor = Executors.newSingleThreadExecutor();
        var blocker = executor.submit(() -> new TransactionTemplate(transactions).execute(status -> {
            jdbc.queryForObject("SELECT id FROM game WHERE id = ? FOR UPDATE", Long.class, b.getId());
            locked.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Lock-timeout test timed out");
            } catch (InterruptedException e) { throw new RuntimeException(e); }
            return null;
        }));
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
        doAnswer(call -> {
            boolean first = once.compareAndSet(true, false);
            if (!first) release.countDown();
            jdbc.execute("SET SESSION innodb_lock_wait_timeout = 1");
            try {
                return realGames.reserve(call.getArgument(0), call.getArgument(1));
            } finally {
                jdbc.execute("SET SESSION innodb_lock_wait_timeout = 50");
            }
        }).when(games).reserve(b.getId(), b.getCategoryId());
        try {
            var created = as(customer, () -> service.create(customer.getId(), 0, request));
            blocker.get(10, TimeUnit.SECONDS);
            verify(games, times(2)).reserve(a.getId(), a.getCategoryId());
            verify(games, times(2)).reserve(b.getId(), b.getCategoryId());
            assertStock(a, 1);
            assertStock(b, 1);
            assertThat(orderCount(customer)).isEqualTo(1);
            assertThat(stateLogCount(created.order().id())).isEqualTo(1);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void paymentAndCancellationFollowBothControlledLockOrders() throws Exception {
        for (boolean payFirst : List.of(true, false)) {
            var customer = customer();
            var game = game(1);
            long id = create(customer, game).order().id();
            var decided = new CountDownLatch(1);
            var resume = new CountDownLatch(1);
            var once = new AtomicBoolean(true);
            var realOrders = sql.getConfiguration().getMapper(RentalOrderMapper.class, sql);
            doAnswer(call -> {
                if (once.compareAndSet(true, false)) {
                    decided.countDown();
                    if (!resume.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Payment/cancel test timed out");
                }
                return realOrders.currentTime();
            }).when(orders).currentTime();
            var executor = Executors.newFixedThreadPool(2);
            try {
                var first = executor.submit(() -> as(customer, () -> payFirst
                        ? service.pay(customer.getId(), 0, id) : service.cancel(customer.getId(), 0, id)));
                assertThat(decided.await(10, TimeUnit.SECONDS)).isTrue();
                var second = executor.submit(() -> {
                    try {
                        return as(customer, () -> payFirst
                                ? service.cancel(customer.getId(), 0, id) : service.pay(customer.getId(), 0, id));
                    } catch (BusinessException error) { return error; }
                });
                awaitOrderLockWait();
                resume.countDown();
                first.get(10, TimeUnit.SECONDS);
                var secondResult = second.get(10, TimeUnit.SECONDS);
                var saved = orders.selectById(id);
                assertThat(saved.getStatus()).isEqualTo(OrderStatus.CANCELLED);
                if (payFirst) {
                    assertThat(secondResult).isInstanceOf(OrderView.class);
                    assertThat(saved.getRefundAmount()).isEqualByComparingTo("36.00");
                } else {
                    assertThat(secondResult).isInstanceOfSatisfying(BusinessException.class,
                            error -> assertThat(error.getCode()).isEqualTo(ErrorCode.ORDER_STATE_CONFLICT));
                    assertThat(saved.getPaidAt()).isNull();
                    assertThat(saved.getRefundAmount()).isNull();
                }
                assertStock(game, 0);
            } finally {
                resume.countDown();
                executor.shutdownNow();
                reset(orders);
            }
        }
    }

    @Test
    void paymentWaitingForOrderLockChecksDeadlineAfterAcquiringIt() throws Exception {
        var customer = customer();
        var game = game(1);
        long id = create(customer, game).order().id();
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var blocker = executor.submit(() -> new TransactionTemplate(transactions).execute(status -> {
                jdbc.queryForObject("SELECT id FROM rental_order WHERE id = ? FOR UPDATE", Long.class, id);
                locked.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Deadline test timed out");
                } catch (InterruptedException e) { throw new RuntimeException(e); }
                expire(id);
                return null;
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            var payment = executor.submit(() -> as(customer, () -> service.pay(customer.getId(), 0, id)));
            awaitOrderLockWait();
            release.countDown();
            blocker.get(10, TimeUnit.SECONDS);
            assertThat(payment.get(10, TimeUnit.SECONDS).order().cancelReason()).isEqualTo(CancelReason.PAYMENT_TIMEOUT);
            assertStock(game, 0);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }


    @Test
    void schedulerAndPaymentRaceAtDeadlineWithoutDoubleRelease() throws Exception {
        var customer = customer();
        var game = game(1);
        long id = create(customer, game).order().id();
        expire(id);
        var results = race(customer, () -> service.pay(customer.getId(), 0, id),
                () -> { task.cancelExpiredOrders(); return null; });
        assertThat(results.get(0)).isInstanceOf(OrderView.class);
        assertThat(orders.selectById(id).getCancelReason()).isEqualTo(CancelReason.PAYMENT_TIMEOUT);
        assertStock(game, 0);
        assertThat(stateLogCount(id)).isEqualTo(2);
    }

    @Test
    void orderCreationRespectsCurrentCatalogAvailabilityAndAllRentalDayBounds() throws Exception {
        var customer = customer();
        var a = game(6);
        var b = game(6);
        jdbc.update("UPDATE game SET daily_rent = 3, deposit = 70 WHERE id = ?", b.getId());
        for (int days : List.of(3, 4, 15, 30)) {
            var request = confirmed(customer, days, a, b);
            var created = as(customer, () -> service.create(customer.getId(), 0, request));
            assertThat(created.order().rentAmount()).isEqualByComparingTo(BigDecimal.valueOf(days * 5L));
            assertThat(created.order().depositAmount()).isEqualByComparingTo("100.00");
        }
        var request = confirmed(customer, 3, a, b);
        jdbc.update("UPDATE game SET published = FALSE WHERE id = ?", b.getId());
        assertCode(() -> as(customer, () -> service.create(customer.getId(), 0, request)), ErrorCode.GAME_NOT_RENTABLE);
        assertStock(a, 4);
        assertStock(b, 4);
        jdbc.update("UPDATE game SET published = TRUE WHERE id = ?", b.getId());
        jdbc.update("UPDATE category SET enabled = FALSE WHERE id = ?", b.getCategoryId());
        assertCode(() -> as(customer, () -> service.create(customer.getId(), 0, request)), ErrorCode.GAME_NOT_RENTABLE);
        assertStock(a, 4);
        assertStock(b, 4);
    }

    @Test
    void expiryLogFailureRollsBackCancellationAndLaterScanCanFinish() throws Exception {
        var customer = customer();
        var game = game(1);
        long id = create(customer, game).order().id();
        expire(id);
        failNextStateLog();
        assertThatThrownBy(() -> as(customer, () -> service.pay(customer.getId(), 0, id)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertStock(game, 1);
        task.cancelExpiredOrders();
        assertThat(orders.selectById(id).getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertStock(game, 0);
    }

    @Test
    void customerOrderPreviewsStayOwnedPagedAndUseSnapshotNamesEvenAfterUnpublishing() throws Exception {
        var owner = customer();
        var other = customer();
        var a = game(5);
        var b = game(5);
        var privateGame = game(5);
        create(other, privateGame);
        var older = create(owner, a);
        var recent = create(owner, a, b);
        jdbc.update("UPDATE game SET name = ?, cover_url = ?, published = FALSE WHERE id = ?",
                "目录中的新名称", "/api/media/covers/updated.jpg", a.getId());

        mvc.perform(get("/api/orders?page=1&pageSize=1").session(session(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list[0].id").value(recent.order().id().toString()))
                .andExpect(jsonPath("$.data.list[0].games.length()").value(2))
                .andExpect(jsonPath("$.data.list[0].games[0].gameId").value(a.getId().toString()))
                .andExpect(jsonPath("$.data.list[0].games[0].gameName").value(a.getName()))
                .andExpect(jsonPath("$.data.list[0].games[0].coverUrl").value("/api/media/covers/updated.jpg"))
                .andExpect(jsonPath("$.data.list[0].games[0].orderId").doesNotExist())
                .andExpect(jsonPath("$.data.list[0].games[1].gameId").value(b.getId().toString()));
        mvc.perform(get("/api/orders?page=2&pageSize=1").session(session(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].id").value(older.order().id().toString()))
                .andExpect(jsonPath("$.data.list[0].games.length()").value(1));
        mvc.perform(get("/api/orders?status=COMPLETED").session(session(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.list").isEmpty());
    }

    @Test
    void adminOrderPreviewsSpanCustomersButStayPagedAndRespectAuthorization() throws Exception {
        var first = customer();
        var second = customer();
        var a = game(2);
        var b = game(2);
        var older = create(first, a);
        var recent = create(second, b);
        jdbc.update("UPDATE game SET name = ?, cover_url = ?, published = FALSE WHERE id = ?",
                "改名后的卡带", "/api/media/covers/admin-preview.jpg", b.getId());
        var admin = customer();
        admin.setRole(AccountRole.ADMIN);
        accounts.updateById(admin);
        try {
            mvc.perform(get("/api/admin/orders")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/admin/orders").session(session(first))).andExpect(status().isForbidden());
            mvc.perform(get("/api/admin/orders?page=1&pageSize=1&status=PENDING_PAYMENT").session(session(admin)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.list.length()").value(1))
                    .andExpect(jsonPath("$.data.list[0].id").value(recent.order().id().toString()))
                    .andExpect(jsonPath("$.data.list[0].games.length()").value(1))
                    .andExpect(jsonPath("$.data.list[0].games[0].gameId").value(b.getId().toString()))
                    .andExpect(jsonPath("$.data.list[0].games[0].gameName").value(b.getName()))
                    .andExpect(jsonPath("$.data.list[0].games[0].coverUrl").value("/api/media/covers/admin-preview.jpg"))
                    .andExpect(jsonPath("$.data.list[0].games[0].orderId").doesNotExist());
            mvc.perform(get("/api/admin/orders?page=2&pageSize=1&status=PENDING_PAYMENT").session(session(admin)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.list[0].id").value(older.order().id().toString()))
                    .andExpect(jsonPath("$.data.list[0].games[0].gameId").value(a.getId().toString()));
            mvc.perform(get("/api/admin/orders").session(session(admin))
                    .param("customerId", first.getId().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(1))
                    .andExpect(jsonPath("$.data.list[0].id").value(older.order().id().toString()));
            mvc.perform(get("/api/orders").session(session(first)).param("customerId", recent.customerId().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(1))
                    .andExpect(jsonPath("$.data.list[0].id").value(older.order().id().toString()));
        } finally {
            admin.setRole(AccountRole.CUSTOMER);
            accounts.updateById(admin);
        }
    }

    private void awaitOrderLockWait() {
        await().atMost(java.time.Duration.ofSeconds(5)).untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM performance_schema.data_lock_waits w
                JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID = w.REQUESTING_ENGINE_LOCK_ID
                WHERE l.OBJECT_NAME = 'rental_order'
                """, Long.class)).isGreaterThan(0));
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

    private long orderCount(Account customer) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM rental_order WHERE customer_id = ?", Long.class, customer.getId());
    }

    private long stateLogCount(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE entity_id = ? AND action = 'ORDER_STATE_CHANGED'", Long.class, id);
    }

    private void assertStock(Game game, int occupied) {
        assertThat(games.selectById(game.getId()).getOccupiedStock()).isEqualTo(occupied);
    }

    private void expire(long id) {
        jdbc.update("UPDATE rental_order SET created_at = CURRENT_TIMESTAMP(6) - INTERVAL 6 MINUTE, payment_due_at = CURRENT_TIMESTAMP(6) - INTERVAL 1 MINUTE WHERE id = ?", id);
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
