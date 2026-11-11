package com.joylink.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.account.AccountRole;
import com.joylink.account.entity.Account;
import com.joylink.account.entity.Address;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.mapper.AddressMapper;
import com.joylink.catalog.entity.Category;
import com.joylink.catalog.entity.Game;
import com.joylink.catalog.mapper.CategoryMapper;
import com.joylink.catalog.mapper.GameMapper;
import com.joylink.notification.entity.MailAttempt;
import com.joylink.notification.entity.ShipmentNotice;
import com.joylink.notification.enums.MailAttemptState;
import com.joylink.notification.mapper.MailAttemptMapper;
import com.joylink.notification.mapper.ShipmentNoticeMapper;
import com.joylink.order.entity.CartItem;
import com.joylink.order.entity.CheckoutConfirmation;
import com.joylink.order.entity.CheckoutRequestContent;
import com.joylink.order.entity.OrderItem;
import com.joylink.order.entity.RentalCart;
import com.joylink.order.entity.RentalOrder;
import com.joylink.order.enums.CancelReason;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.enums.PaymentResult;
import com.joylink.order.enums.ReceiptSource;
import com.joylink.order.enums.RefundResult;
import com.joylink.order.mapper.CartItemMapper;
import com.joylink.order.mapper.CheckoutConfirmationMapper;
import com.joylink.order.mapper.OrderItemMapper;
import com.joylink.order.mapper.RentalCartMapper;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.shared.audit.OperationLog;
import com.joylink.shared.audit.OperationLogMapper;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 使用 test-mysql.sh 在一次性 MySQL 中加载正式 schema；测试数据逐例回滚。 */
@EnabledIfEnvironmentVariable(named = "JOYLINK_PERSISTENCE_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_persistence_test")
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=${JOYLINK_PERSISTENCE_TEST_DB_URL}?connectionTimeZone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}",
        "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
@Transactional
class PersistenceIntegrationTests {
    private static final LocalDateTime TIME = LocalDateTime.of(2026, 10, 14, 1, 2, 3, 123456000);

    @Autowired AccountMapper accounts;
    @Autowired AddressMapper addresses;
    @Autowired CategoryMapper categories;
    @Autowired GameMapper games;
    @Autowired RentalCartMapper carts;
    @Autowired CartItemMapper cartItems;
    @Autowired CheckoutConfirmationMapper confirmations;
    @Autowired RentalOrderMapper orders;
    @Autowired OrderItemMapper orderItems;
    @Autowired ShipmentNoticeMapper notices;
    @Autowired MailAttemptMapper attempts;
    @Autowired OperationLogMapper logs;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    @Test
    void schemaContainsExactlyTheTwelveDesignedTables() {
        assertThat(jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()", String.class))
                .containsExactlyInAnyOrder("account", "address", "category", "game", "rental_cart", "cart_item",
                        "checkout_confirmation", "rental_order", "order_item", "shipment_notice", "mail_attempt", "operation_log");
    }

    @Test
    void accountsAndAddressesSupportCrudWithCaseInsensitiveUsernameAndSharedEmail() {
        var account = account();
        var loaded = accounts.selectById(account.getId());
        assertThat(loaded).usingRecursiveComparison().isEqualTo(account);
        assertThat(jdbc.queryForObject("SELECT role FROM account WHERE id = ?", String.class, account.getId()))
                .isEqualTo("CUSTOMER");
        account.setNickname("新的昵称");
        assertThat(accounts.updateById(account)).isEqualTo(1);
        assertThat(accounts.selectById(account.getId()).getNickname()).isEqualTo("新的昵称");
        var duplicate = account();
        duplicate.setUsername(account.getUsername().toUpperCase(java.util.Locale.ROOT));
        assertThatThrownBy(() -> accounts.updateById(duplicate)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(duplicate.getEmail()).isEqualTo(account.getEmail());

        var address = address(account);
        assertThat(addresses.selectById(address.getId())).usingRecursiveComparison().isEqualTo(address);
        address.setAddressText("南京市新的地址");
        assertThat(addresses.updateById(address)).isEqualTo(1);
        assertThat(addresses.selectById(address.getId()).getAddressText()).isEqualTo("南京市新的地址");
        assertThatThrownBy(() -> accounts.deleteById(account.getId())).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(addresses.deleteById(address.getId())).isEqualTo(1);
        assertThat(addresses.selectById(address.getId())).isNull();
        assertThat(accounts.deleteById(account.getId())).isEqualTo(1);
        rejectsCheck("UPDATE account SET role = 'customer' WHERE id = ?", duplicate.getId());
    }

    @Test
    void categoryGameJsonPricesAndPaginationUseRealMapperSql() {
        var category = category();
        assertThat(categories.selectById(category.getId())).usingRecursiveComparison().isEqualTo(category);
        var first = game(category);
        var second = game(category);
        first.setDailyRent(new BigDecimal("9999999999.99"));
        first.setLanguages(List.of("zh-CN", "en-US"));
        first.setMinPlayers(1);
        first.setMaxPlayers(12);
        assertThat(games.updateById(first)).isEqualTo(1);
        assertThat(games.selectById(first.getId())).usingRecursiveComparison().isEqualTo(first);
        var page = games.selectPage(new Page<>(2, 1), Wrappers.<Game>lambdaQuery()
                .eq(Game::getCategoryId, category.getId()).orderByAsc(Game::getId));
        assertThat(page.getTotal()).isEqualTo(2);
        assertThat(page.getRecords()).extracting(Game::getId).containsExactly(second.getId());
        assertThatThrownBy(() -> categories.deleteById(category.getId())).isInstanceOf(DataIntegrityViolationException.class);
        rejectsCheck("UPDATE game SET occupied_stock = total_stock + 1 WHERE id = ?", first.getId());
        rejectsCheck("UPDATE game SET daily_rent = -1 WHERE id = ?", first.getId());
        rejectsCheck("UPDATE game SET published = 2 WHERE id = ?", first.getId());
        rejectsCheck("UPDATE game SET languages = JSON_OBJECT() WHERE id = ?", first.getId());
        rejectsCheck("UPDATE game SET min_players = 0 WHERE id = ?", first.getId());
        rejectsCheck("UPDATE game SET max_players = min_players - 1 WHERE id = ?", first.getId());
        assertThat(jdbc.update("UPDATE game SET total_stock = total_stock WHERE id = ?", first.getId())).isEqualTo(1);
    }

    @Test
    void cartsUseAssignedOwnerIdAndCompositeKeysWithoutAffectingOtherRows() {
        var one = cart(account());
        var two = cart(account());
        var category = category();
        var gameOne = game(category);
        var gameTwo = game(category);
        cartItem(one, gameOne);
        cartItem(one, gameTwo);
        cartItem(two, gameOne);
        assertThat(carts.selectById(one.getCustomerId())).usingRecursiveComparison().isEqualTo(one);
        one.setRentalDays(30);
        assertThat(carts.updateById(one)).isEqualTo(1);
        assertThat(carts.update(null, Wrappers.<RentalCart>lambdaUpdate()
                .eq(RentalCart::getCustomerId, one.getCustomerId()).set(RentalCart::getRentalDays, null))).isEqualTo(1);
        assertThat(carts.selectById(one.getCustomerId()).getRentalDays()).isNull();
        assertThatThrownBy(() -> cartItem(one, gameOne)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(cartItems.selectByKey(one.getCustomerId(), gameOne.getId()))
                .extracting(CartItem::getCustomerId, CartItem::getGameId)
                .containsExactly(one.getCustomerId(), gameOne.getId());
        assertThat(cartItems.deleteByKey(one.getCustomerId(), gameOne.getId())).isEqualTo(1);
        assertThat(cartItems.selectByKey(one.getCustomerId(), gameOne.getId())).isNull();
        assertThat(cartItems.deleteByKey(one.getCustomerId(), gameOne.getId())).isZero();
        assertThat(cartItems.selectByCustomerId(one.getCustomerId()))
                .extracting(CartItem::getGameId).containsExactly(gameTwo.getId());
        assertThat(cartItems.selectByCustomerId(two.getCustomerId()))
                .extracting(CartItem::getGameId).containsExactly(gameOne.getId());
        rejectsCheck("UPDATE rental_cart SET rental_days = 31 WHERE customer_id = ?", one.getCustomerId());
    }

    @Test
    void confirmationsPreserveUuidBinaryEncodingAndTypedJsonAndAreUniquePerCustomer() {
        var customer = account();
        var confirmation = confirmation(customer);
        confirmation.setRequestContent(new CheckoutRequestContent(List.of(3L, 3000000000L), 30, 4000000000L));
        assertThat(confirmations.updateById(confirmation)).isEqualTo(1);
        assertThat(confirmations.selectById(confirmation.getId())).usingRecursiveComparison().isEqualTo(confirmation);
        assertThat(jdbc.queryForObject("SELECT BIN_TO_UUID(confirmation_key) FROM checkout_confirmation WHERE id = ?",
                String.class, confirmation.getId())).isEqualTo(confirmation.getConfirmationKey().toString());
        assertThat(confirmations.selectOne(Wrappers.<CheckoutConfirmation>lambdaQuery()
                .eq(CheckoutConfirmation::getConfirmationKey, confirmation.getConfirmationKey())
                .eq(CheckoutConfirmation::getCustomerId, customer.getId())).getId()).isEqualTo(confirmation.getId());
        confirmation.setId(null);
        assertThatThrownBy(() -> confirmations.insert(confirmation)).isInstanceOf(DataIntegrityViolationException.class);
        confirmation.setCustomerId(account().getId());
        assertThat(confirmations.insert(confirmation)).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void everyOrderStateRoundTripsWithMicrosecondTimesAmountsAndNullableFields(OrderStatus state) {
        order(state);
        var order = order(state);
        assertThat(orders.selectById(order.getId())).usingRecursiveComparison().isEqualTo(order);
        assertThat(orders.selectOne(Wrappers.<RentalOrder>lambdaQuery()
                .eq(RentalOrder::getId, order.getId()).eq(RentalOrder::getStatus, state)))
                .usingRecursiveComparison().isEqualTo(order);
        assertThat(jdbc.queryForObject("SELECT status FROM rental_order WHERE id = ?", String.class, order.getId()))
                .isEqualTo(state.name());
    }

    @Test
    void paidCancellationAndCustomerReceiptAreRepresentable() {
        var cancelled = order(OrderStatus.PENDING_SHIPMENT);
        cancelled.setStatus(OrderStatus.CANCELLED);
        cancelled.setCancelledAt(TIME.plusMinutes(3));
        cancelled.setCancelReason(CancelReason.CUSTOMER);
        cancelled.setRefundResult(RefundResult.SUCCESS);
        cancelled.setRefundAmount(cancelled.getRentAmount().add(cancelled.getDepositAmount()));
        cancelled.setRefundedAt(cancelled.getCancelledAt());
        assertThat(orders.updateById(cancelled)).isEqualTo(1);
        assertThat(orders.selectById(cancelled.getId())).usingRecursiveComparison().isEqualTo(cancelled);
        var renting = order(OrderStatus.RENTING);
        renting.setReceivedAt(renting.getShippedAt().plusHours(1));
        renting.setReceiptSource(ReceiptSource.CUSTOMER);
        renting.setReturnDueAt(renting.getReceivedAt().plusDays(renting.getRentalDays()));
        assertThat(orders.updateById(renting)).isEqualTo(1);
        assertThat(orders.selectById(renting.getId())).usingRecursiveComparison().isEqualTo(renting);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "status = 'UNKNOWN'", "status = 'pending_payment'", "rental_days = 2", "rental_days = 31",
        "rent_amount = -1", "payment_due_at = created_at",
        "payment_result = 'SUCCESS'", "paid_at = payment_due_at",
        "cancelled_at = created_at", "cancel_reason = 'CUSTOMER'",
        "refund_result = 'SUCCESS'", "refund_amount = 0", "refunded_at = created_at",
        "shipping_tracking = 'x'", "shipped_at = created_at", "auto_receive_at = created_at",
        "received_at = created_at", "receipt_source = 'CUSTOMER'", "return_due_at = created_at",
        "return_tracking = 'x'", "return_submitted_at = created_at", "completed_at = created_at",
        "status = 'PENDING_SHIPMENT'", "status = 'CANCELLED'", "status = 'COMPLETED'"
    })
    void orderChecksRejectIncompleteGroupsAndInvalidStates(String assignments) {
        var order = order(OrderStatus.PENDING_PAYMENT);
        // assignments 仅来自上方固定测试常量，生产 Mapper 不接受 SQL 片段。
        rejectsCheck("UPDATE rental_order SET " + assignments + " WHERE id = ?", order.getId());
        assertThat(orders.selectById(order.getId())).usingRecursiveComparison().isEqualTo(order);
    }

    @Test
    void orderItemsKeepCompositeKeysAndSnapshotsAfterSourceChanges() {
        var first = order(OrderStatus.PENDING_PAYMENT);
        var second = order(OrderStatus.PENDING_PAYMENT);
        var customer = accounts.selectById(first.getCustomerId());
        var address = address(customer);
        var game = game(category());
        var firstItem = orderItem(first, game);
        var secondItem = orderItem(second, game);
        assertThatThrownBy(() -> orderItems.insert(firstItem)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> {
            first.setId(null);
            orders.insert(first);
        }).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(addresses.deleteById(address.getId())).isEqualTo(1);
        game.setName("改名后");
        game.setDailyRent(new BigDecimal("1.00"));
        games.updateById(game);
        assertThat(orderItems.selectByKey(firstItem.getOrderId(), game.getId()))
                .usingRecursiveComparison().isEqualTo(firstItem);
        assertThat(orderItems.selectByOrderId(second.getId()))
                .singleElement().usingRecursiveComparison().isEqualTo(secondItem);
        assertThat(orders.selectById(firstItem.getOrderId()).getAddressText()).isEqualTo("南京市测试地址");
    }

    @Test
    void shipmentNoticesKeepContentAndUniqueOrderReferences() {
        var notice = notice(order(OrderStatus.SHIPPED));
        assertThat(notices.selectById(notice.getOrderId())).usingRecursiveComparison().isEqualTo(notice);
        assertThatThrownBy(() -> notices.insert(notice)).isInstanceOf(DataIntegrityViolationException.class);
        notice.setOrderId(0L);
        assertThatThrownBy(() -> notices.insert(notice)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForList("SELECT column_name FROM information_schema.columns "
                + "WHERE table_schema = DATABASE() AND table_name = 'shipment_notice'", String.class))
                .containsExactlyInAnyOrder("order_id", "recipient_email", "subject", "body", "created_at");
    }

    @ParameterizedTest
    @EnumSource(MailAttemptState.class)
    void mailRequestStatesAndOptionalResultsRoundTrip(MailAttemptState state) {
        var attempt = attempt(notice(order(OrderStatus.SHIPPED)), state);
        assertThat(attempts.selectById(attempt.getId())).usingRecursiveComparison().isEqualTo(attempt);
        assertThat(jdbc.queryForObject("SELECT state FROM mail_attempt WHERE id = ?", String.class, attempt.getId()))
                .isEqualTo(state.name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"READY", "SUCCESS", "queued", "INVALID"})
    void mailRequestChecksRejectOldAndUnknownStates(String state) {
        var attempt = attempt(notice(order(OrderStatus.SHIPPED)), MailAttemptState.PENDING);
        rejectsCheck("UPDATE mail_attempt SET state = ? WHERE id = ?", state, attempt.getId());
        assertThat(attempts.selectById(attempt.getId()).getState()).isEqualTo(MailAttemptState.PENDING);
    }

    @Test
    void mailRequestKeysAreUniqueWithinAndAcrossNotices() {
        var first = attempt(notice(order(OrderStatus.SHIPPED)), MailAttemptState.PENDING);
        var second = attempt(notice(order(OrderStatus.SHIPPED)), MailAttemptState.PENDING);
        var secondKey = second.getRequestKey();
        second.setRequestKey(first.getRequestKey());
        assertThatThrownBy(() -> attempts.updateById(second)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(attempts.selectById(second.getId()).getRequestKey()).isEqualTo(secondKey);
        first.setId(null);
        assertThatThrownBy(() -> attempts.insert(first)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void mailRequestUpdatesPreserveEarlierRequestsAndNoticeContent() {
        var notice = notice(order(OrderStatus.SHIPPED));
        var first = attempt(notice, MailAttemptState.FAILED);
        var current = attempt(notice, MailAttemptState.UNKNOWN);
        var platformId = "platform-message:" + "x".repeat(300);
        var updatedAt = TIME.plusHours(2).plusSeconds(3);
        assertThat(attempts.update(null, Wrappers.<MailAttempt>lambdaUpdate()
                .eq(MailAttempt::getId, current.getId())
                .set(MailAttempt::getPlatformMessageId, platformId)
                .set(MailAttempt::getState, MailAttemptState.SUBMITTED)
                .set(MailAttempt::getUpdatedAt, updatedAt)
                .set(MailAttempt::getFailureReason, null))).isEqualTo(1);
        var loaded = attempts.selectById(current.getId());
        assertThat(loaded.getRequestKey()).isEqualTo(current.getRequestKey());
        assertThat(loaded.getCreatedAt()).isEqualTo(current.getCreatedAt());
        assertThat(loaded.getUpdatedAt()).isEqualTo(updatedAt);
        assertThat(loaded.getPlatformMessageId()).isEqualTo(platformId);
        assertThat(loaded.getState()).isEqualTo(MailAttemptState.SUBMITTED);
        assertThat(loaded.getFailureReason()).isNull();
        assertThat(attempts.selectById(first.getId())).usingRecursiveComparison().isEqualTo(first);
        assertThat(notices.selectById(notice.getOrderId())).usingRecursiveComparison().isEqualTo(notice);
        assertThat(attempts.selectPage(new Page<MailAttempt>(1, 1, false), Wrappers.<MailAttempt>lambdaQuery()
                .eq(MailAttempt::getNoticeOrderId, notice.getOrderId()).orderByDesc(MailAttempt::getId)).getRecords())
                .extracting(MailAttempt::getId).containsExactly(current.getId());
        assertThat(attempts.selectList(Wrappers.<MailAttempt>lambdaQuery()
                .eq(MailAttempt::getNoticeOrderId, notice.getOrderId()).orderByAsc(MailAttempt::getId)))
                .extracting(MailAttempt::getId).containsExactly(first.getId(), current.getId());
        assertThatThrownBy(() -> notices.deleteById(notice.getOrderId())).isInstanceOf(DataIntegrityViolationException.class);
        current.setNoticeOrderId(0L);
        assertThatThrownBy(() -> attempts.updateById(current)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void operationLogsPreserveJsonNullAndSeparateEffectiveAndRecordedTimes() throws Exception {
        var order = order(OrderStatus.PENDING_PAYMENT);
        var log = new OperationLog();
        log.setActorKind(ActorKind.CUSTOMER);
        log.setActorId(order.getCustomerId());
        log.setSource(OperationSource.REQUEST);
        log.setAction(OperationAction.ORDER_STATE_CHANGED);
        log.setEntityType(EntityType.ORDER);
        log.setEntityId(order.getId());
        log.setResult(OperationResult.SUCCESS);
        log.setDetail(json.readTree("{\"from_status\":null,\"to_status\":\"PENDING_PAYMENT\",\"reason\":\"创建订单\"}"));
        log.setOccurredAt(TIME);
        log.setRecordedAt(TIME.plusSeconds(1));
        assertThat(logs.insert(log)).isEqualTo(1);
        assertThat(logs.selectById(log.getId())).usingRecursiveComparison().isEqualTo(log);
        log.setId(null);
        log.setActorKind(ActorKind.SYSTEM);
        log.setActorId(null);
        log.setSource(OperationSource.SCHEDULER);
        log.setDetail(json.readTree("{\"from_status\":\"SHIPPED\",\"to_status\":\"RENTING\",\"reason\":\"自动收货\"}"));
        assertThat(logs.insert(log)).isEqualTo(1);
        assertThat(logs.selectById(log.getId())).usingRecursiveComparison().isEqualTo(log);
        rejectsCheck("UPDATE operation_log SET detail = JSON_OBJECT() WHERE id = ?", log.getId());
    }

    private void rejectsCheck(String sql, Object... arguments) {
        // MySQL 3819 使用 HY000，Spring 默认翻译不保证是 DataIntegrityViolationException。
        assertThatThrownBy(() -> jdbc.update(sql, arguments))
                .isInstanceOf(org.springframework.dao.DataAccessException.class)
                .rootCause().isInstanceOfSatisfying(java.sql.SQLException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(3819));
    }

    private Account account() {
        var account = new Account();
        account.setUsername("u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        account.setPasswordHash("$2a$10$test.only.not.a.real.login.hash");
        account.setAuthVersion(0L);
        account.setNickname("测试顾客");
        account.setEmail("shared@example.invalid");
        account.setRole(AccountRole.CUSTOMER);
        account.setCreatedAt(TIME);
        accounts.insert(account);
        assertThat(account.getId()).isPositive();
        return account;
    }

    private Address address(Account account) {
        var address = new Address();
        address.setCustomerId(account.getId());
        address.setRecipientName("测试收件人");
        address.setPhone("13800000000");
        address.setAddressText("南京市测试地址");
        addresses.insert(address);
        return address;
    }

    private Category category() {
        var category = new Category();
        category.setName("测试分类");
        category.setEnabled(true);
        categories.insert(category);
        return category;
    }

    private Game game(Category category) {
        var game = new Game();
        game.setCategoryId(category.getId());
        game.setName("测试游戏");
        game.setLanguages(List.of("zh-CN"));
        game.setMinPlayers(1);
        game.setMaxPlayers(2);
        game.setDailyRent(new BigDecimal("12.34"));
        game.setDeposit(new BigDecimal("100.00"));
        game.setTotalStock(3);
        game.setOccupiedStock(0);
        game.setPublished(true);
        games.insert(game);
        return game;
    }

    private RentalCart cart(Account account) {
        var cart = new RentalCart();
        cart.setCustomerId(account.getId());
        carts.insert(cart);
        return cart;
    }

    private void cartItem(RentalCart cart, Game game) {
        var item = new CartItem();
        item.setCustomerId(cart.getCustomerId());
        item.setGameId(game.getId());
        cartItems.insert(item);
    }

    private CheckoutConfirmation confirmation(Account account) {
        var confirmation = new CheckoutConfirmation();
        confirmation.setCustomerId(account.getId());
        confirmation.setConfirmationKey(UUID.randomUUID());
        confirmation.setRequestContent(new CheckoutRequestContent(List.of(1L), 3, 1L));
        confirmation.setCreatedAt(TIME);
        confirmations.insert(confirmation);
        return confirmation;
    }

    private RentalOrder order(OrderStatus state) {
        var customer = account();
        var confirmation = confirmation(customer);
        var order = new RentalOrder();
        order.setCustomerId(customer.getId());
        order.setConfirmationId(confirmation.getId());
        order.setStatus(state);
        order.setRentalDays(3);
        order.setRentAmount(new BigDecimal("123456789012.34"));
        order.setDepositAmount(new BigDecimal("200.00"));
        order.setRecipientName("测试收件人");
        order.setPhone("13800000000");
        order.setAddressText("南京市测试地址");
        order.setCreatedAt(TIME);
        order.setPaymentDueAt(TIME.plusMinutes(5));
        if (state == OrderStatus.CANCELLED) {
            order.setCancelledAt(order.getPaymentDueAt());
            order.setCancelReason(CancelReason.PAYMENT_TIMEOUT);
        } else if (state != OrderStatus.PENDING_PAYMENT) {
            order.setPaymentResult(PaymentResult.SUCCESS);
            order.setPaidAt(TIME.plusMinutes(1));
        }
        if (List.of(OrderStatus.SHIPPED, OrderStatus.RENTING, OrderStatus.RETURNING, OrderStatus.COMPLETED).contains(state)) {
            order.setShippingTracking("SHIP-测试-001");
            order.setShippedAt(TIME.plusHours(1));
            order.setAutoReceiveAt(order.getShippedAt().plusHours(72));
        }
        if (List.of(OrderStatus.RENTING, OrderStatus.RETURNING, OrderStatus.COMPLETED).contains(state)) {
            order.setReceivedAt(order.getAutoReceiveAt());
            order.setReceiptSource(ReceiptSource.SYSTEM);
            order.setReturnDueAt(order.getReceivedAt().plusDays(3));
        }
        if (List.of(OrderStatus.RETURNING, OrderStatus.COMPLETED).contains(state)) {
            order.setReturnTracking("RETURN-测试-001");
            order.setReturnSubmittedAt(order.getReturnDueAt().minusHours(1));
        }
        if (state == OrderStatus.COMPLETED) {
            order.setCompletedAt(order.getReturnSubmittedAt().plusDays(1));
            order.setRefundResult(RefundResult.SUCCESS);
            order.setRefundAmount(order.getDepositAmount());
            order.setRefundedAt(order.getCompletedAt());
        }
        orders.insert(order);
        return order;
    }

    private OrderItem orderItem(RentalOrder order, Game game) {
        var item = new OrderItem();
        item.setOrderId(order.getId());
        item.setGameId(game.getId());
        item.setGameNameSnapshot(game.getName());
        item.setDailyRentSnapshot(game.getDailyRent());
        item.setDepositSnapshot(game.getDeposit());
        orderItems.insert(item);
        return item;
    }

    private ShipmentNotice notice(RentalOrder order) {
        var notice = new ShipmentNotice();
        notice.setOrderId(order.getId());
        notice.setRecipientEmail("frozen@example.invalid");
        notice.setSubject("发货通知");
        notice.setBody("测试正文");
        notice.setCreatedAt(order.getShippedAt());
        notices.insert(notice);
        return notice;
    }

    private MailAttempt attempt(ShipmentNotice notice, MailAttemptState state) {
        var attempt = new MailAttempt();
        attempt.setNoticeOrderId(notice.getOrderId());
        attempt.setRequestKey(UUID.randomUUID().toString());
        attempt.setState(state);
        attempt.setCreatedAt(TIME.plusHours(1));
        attempt.setUpdatedAt(attempt.getCreatedAt());
        if (state == MailAttemptState.QUEUED || state == MailAttemptState.SUBMITTED
                || state == MailAttemptState.CANCELLED) {
            attempt.setPlatformMessageId("platform-message:" + UUID.randomUUID());
        }
        if (state == MailAttemptState.FAILED || state == MailAttemptState.UNKNOWN) {
            attempt.setFailureReason("邮件 API 返回的受控原因");
        }
        assertThat(attempts.insert(attempt)).isEqualTo(1);
        assertThat(attempt.getId()).isPositive();
        return attempt;
    }
}
