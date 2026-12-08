package com.joylink.order.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.joylink.account.service.AccountService;
import com.joylink.account.service.AddressService;
import com.joylink.catalog.CategoryChangedException;
import com.joylink.catalog.service.CatalogService;
import com.joylink.catalog.service.InventoryService;
import com.joylink.notification.service.ShipmentNoticeService;
import com.joylink.order.dto.CheckoutRequest;
import com.joylink.order.dto.ConfirmationView;
import com.joylink.order.dto.CreateOrderRequest;
import com.joylink.order.dto.OrderListItem;
import com.joylink.order.dto.OrderGamePreview;
import com.joylink.order.dto.OrderQuery;
import com.joylink.order.dto.AdminOrderQuery;
import com.joylink.order.dto.OrderSummary;
import com.joylink.order.dto.OrderView;
import com.joylink.order.dto.TrackingRequest;
import com.joylink.order.entity.CheckoutConfirmation;
import com.joylink.order.entity.CheckoutRequestContent;
import com.joylink.order.entity.OrderItem;
import com.joylink.order.entity.RentalOrder;
import com.joylink.order.enums.CancelReason;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.enums.PaymentResult;
import com.joylink.order.enums.RefundResult;
import com.joylink.order.enums.ReceiptSource;
import com.joylink.order.mapper.CheckoutConfirmationMapper;
import com.joylink.order.mapper.OrderItemMapper;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.service.OrderService;
import com.joylink.shared.audit.OperationLogEntry;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.response.PageResult;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@Slf4j
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NEVER)
public class DefaultOrderService implements OrderService {
    private final CheckoutConfirmationMapper confirmations;
    private final RentalOrderMapper orders;
    private final OrderItemMapper items;
    private final AccountService accounts;
    private final AddressService addresses;
    private final InventoryService inventory;
    private final CatalogService catalog;
    private final ShipmentNoticeService notices;
    private final OperationLogService logs;
    private final PlatformTransactionManager transactionManager;
    @Value("${joylink.order.transaction-attempts:3}")
    private int transactionAttempts;
    @Value("${joylink.order.transaction-timeout-seconds:10}")
    private int transactionTimeoutSeconds;

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    public ConfirmationView confirm(long customerId, long authVersion, UUID key, CheckoutRequest request) {
        var content = request.normalized();
        try {
            return transaction().execute(status -> {
                accounts.checkSessionForOperation(customerId, authVersion);
                var existing = findConfirmation(customerId, key, false);
                if (existing != null) return confirmationView(matching(existing, content));
                var confirmation = new CheckoutConfirmation();
                confirmation.setCustomerId(customerId);
                confirmation.setConfirmationKey(key);
                confirmation.setRequestContent(content);
                confirmations.insert(confirmation);
                return confirmationView(confirmation);
            });
        } catch (DuplicateKeyException exception) {
            // 唯一键冲突的事务已经结束；在新事务中读取并比较先提交的内容。
            return transaction().execute(status ->
                    confirmationView(matching(requireConfirmation(customerId, key, false), content)));
        }
    }

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ConfirmationView getConfirmation(long customerId, UUID key) {
        return confirmationView(requireConfirmation(customerId, key, false));
    }

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderView create(long customerId, long authVersion, CreateOrderRequest request) {
        return execute(customerId, OperationAction.ORDER_CREATE, null, () -> {
            var confirmation = matching(requireConfirmation(customerId, request.confirmationKey(), true),
                    request.content().normalized());
            accounts.checkSessionForOperation(customerId, authVersion);
            var original = orders.selectOne(Wrappers.<RentalOrder>lambdaQuery()
                    .eq(RentalOrder::getConfirmationId, confirmation.getId()));
            if (original != null) return view(original);
            var content = confirmation.getRequestContent();
            var address = addresses.getForCheckout(customerId, content.addressId());
            var reserved = inventory.reserve(content.gameIds());
            var rent = reserved.stream().map(game -> game.dailyRent().multiply(BigDecimal.valueOf(content.rentalDays())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            var deposit = reserved.stream().map(game -> game.deposit()).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (rent.add(deposit).compareTo(new BigDecimal("9999999999999999.99")) > 0) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, "订单金额超出允许范围，请减少游戏条目");
            }
            var order = new RentalOrder();
            order.setCustomerId(customerId);
            order.setConfirmationId(confirmation.getId());
            order.setStatus(OrderStatus.PENDING_PAYMENT);
            order.setRentalDays(content.rentalDays());
            order.setRentAmount(rent);
            order.setDepositAmount(deposit);
            order.setRecipientName(address.getRecipientName());
            order.setPhone(address.getPhone());
            order.setAddressText(address.getAddressText());
            var now = orders.currentTime();
            order.setCreatedAt(now);
            order.setPaymentDueAt(now.plusMinutes(5));
            orders.insert(order);
            for (var game : reserved) {
                var item = new OrderItem();
                item.setOrderId(order.getId());
                item.setGameId(game.id());
                item.setGameNameSnapshot(game.name());
                item.setDailyRentSnapshot(game.dailyRent());
                item.setDepositSnapshot(game.deposit());
                items.insert(item);
            }
            recordState(order, null, customerId, "顾客创建订单", now, 1);
            return view(order);
        });
    }

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderView pay(long customerId, long authVersion, long orderId) {
        return execute(customerId, OperationAction.ORDER_PAY, orderId, () -> {
            var order = lockOwnedOrder(customerId, authVersion, orderId);
            if (order.getPaymentResult() == PaymentResult.SUCCESS) return view(order);
            if (order.getStatus() == OrderStatus.CANCELLED
                    && order.getCancelReason() == CancelReason.PAYMENT_TIMEOUT) return view(order);
            if (order.getStatus() != OrderStatus.PENDING_PAYMENT) throw new BusinessException(ErrorCode.ORDER_STATE_CONFLICT);
            var now = orders.currentTime();
            if (!now.isBefore(order.getPaymentDueAt())) {
                // 正常返回，等待本次取消、释放和日志提交；HTTP 层随后给出到期响应。
                return cancelInTransaction(order, CancelReason.PAYMENT_TIMEOUT, customerId, now);
            }
            order.setStatus(OrderStatus.PENDING_SHIPMENT);
            order.setPaidAt(now);
            order.setPaymentResult(PaymentResult.SUCCESS);
            if (orders.update(order, Wrappers.<RentalOrder>lambdaUpdate()
                    .eq(RentalOrder::getId, orderId).eq(RentalOrder::getStatus, OrderStatus.PENDING_PAYMENT)
                    .isNull(RentalOrder::getPaidAt)) == 1) {
                recordState(order, OrderStatus.PENDING_PAYMENT, customerId, "顾客模拟支付", now, 0);
            }
            return view(orders.selectById(orderId));
        });
    }

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderView cancel(long customerId, long authVersion, long orderId) {
        return execute(customerId, OperationAction.ORDER_CANCEL, orderId, () -> {
            var order = lockOwnedOrder(customerId, authVersion, orderId);
            if (order.getStatus() == OrderStatus.CANCELLED) return view(order);
            if (order.getStatus() != OrderStatus.PENDING_PAYMENT && order.getStatus() != OrderStatus.PENDING_SHIPMENT) {
                throw new BusinessException(ErrorCode.ORDER_STATE_CONFLICT, "订单已发货，请通过归还流程处理");
            }
            return cancelInTransaction(order, CancelReason.CUSTOMER, customerId, orders.currentTime());
        });
    }

    @Override
    public void cancelExpiredOrders() {
        var due = orders.selectPage(new Page<RentalOrder>(1, 100, false), Wrappers.<RentalOrder>lambdaQuery()
                .select(RentalOrder::getId).eq(RentalOrder::getStatus, OrderStatus.PENDING_PAYMENT)
                .le(RentalOrder::getPaymentDueAt, orders.currentTime())
                .orderByAsc(RentalOrder::getPaymentDueAt, RentalOrder::getId)).getRecords();
        for (var candidate : due) {
            try {
                execute(null, OperationAction.ORDER_CANCEL, candidate.getId(), () -> {
                    var order = findOrder(candidate.getId(), null, true);
                    var now = orders.currentTime();
                    if (order.getStatus() == OrderStatus.PENDING_PAYMENT && !now.isBefore(order.getPaymentDueAt())) {
                        cancelInTransaction(order, CancelReason.PAYMENT_TIMEOUT, null, now);
                    }
                    return null;
                });
            } catch (RuntimeException exception) {
                // 单笔失败已回滚；继续其他候选，失败订单留待下一次扫描。
                log.error("取消到期订单失败，orderId={} exception={} stack={}", candidate.getId(),
                        exception.getClass().getName(), Arrays.toString(exception.getStackTrace()));
            }
        }
    }

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<OrderListItem> list(long customerId, OrderQuery query) {
        return withGamePreviews(listOrders(customerId, query));
    }

    private PageResult<OrderListItem> withGamePreviews(PageResult<OrderSummary> page) {
        if (page.list().isEmpty()) return new PageResult<>(List.of(), page.total(), page.page(), page.pageSize());
        var previews = items.selectPreviews(page.list().stream().map(OrderSummary::id).toList()).stream()
                .map(cover -> new OrderGamePreview(cover.orderId(), cover.gameId(), cover.gameName(), catalog.thumbnailUrl(cover.coverUrl())))
                .collect(Collectors.groupingBy(OrderGamePreview::orderId));
        return new PageResult<>(page.list().stream()
                .map(order -> new OrderListItem(order, previews.getOrDefault(order.id(), List.of())))
                .toList(), page.total(), page.page(), page.pageSize());
    }

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrderView get(long customerId, long orderId) {
        return view(findOrder(orderId, customerId, false));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<OrderListItem> listForAdmin(AdminOrderQuery query) {
        return withGamePreviews(listOrders(query.getCustomerId(), query));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrderView getForAdmin(long orderId) {
        return view(findOrder(orderId, null, false));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public OrderView ship(long adminId, long authVersion, long orderId, TrackingRequest request) {
        var shipment = execute(ActorKind.ADMIN, adminId, OperationAction.ORDER_SHIP, orderId, () -> {
            var order = findOrder(orderId, null, true);
            accounts.checkSessionForOperation(adminId, authVersion);
            if (order.getShippedAt() != null) return new ShipmentResult(view(order), null);
            requireStatus(order, OrderStatus.PENDING_SHIPMENT);
            var email = accounts.getEmailForShipment(order.getCustomerId());
            var now = orders.currentTime();
            order.setStatus(OrderStatus.SHIPPED);
            order.setShippingTracking(request.tracking());
            order.setShippedAt(now);
            order.setAutoReceiveAt(now.plusHours(72));
            Long attemptId = null;
            if (orders.update(order, Wrappers.<RentalOrder>lambdaUpdate().eq(RentalOrder::getId, orderId)
                    .eq(RentalOrder::getStatus, OrderStatus.PENDING_SHIPMENT).isNull(RentalOrder::getShippedAt)) == 1) {
                attemptId = notices.register(orderId, email, request.tracking(), now);
                recordState(order, OrderStatus.PENDING_SHIPMENT, ActorKind.ADMIN, adminId, OperationSource.REQUEST,
                        "管理员发货", now, 0);
            }
            return new ShipmentResult(view(orders.selectById(orderId)), attemptId);
        });
        // execute 返回时发货事务及锁已结束；邮件失败不能撤销发货。
        if (shipment.attemptId() != null) notices.submitInitial(shipment.attemptId());
        return shipment.order();
    }

    private record ShipmentResult(OrderView order, Long attemptId) {}

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderView receive(long customerId, long authVersion, long orderId) {
        return execute(customerId, OperationAction.ORDER_RECEIVE, orderId, () -> {
            var order = lockOwnedOrder(customerId, authVersion, orderId);
            if (order.getReceivedAt() != null) return view(order);
            requireStatus(order, OrderStatus.SHIPPED);
            receiveInTransaction(order, customerId, orders.currentTime());
            return view(orders.selectById(orderId));
        });
    }

    @Override
    public void receiveDueOrders() {
        var due = orders.selectPage(new Page<RentalOrder>(1, 100, false), Wrappers.<RentalOrder>lambdaQuery()
                .select(RentalOrder::getId).eq(RentalOrder::getStatus, OrderStatus.SHIPPED)
                .le(RentalOrder::getAutoReceiveAt, orders.currentTime())
                .orderByAsc(RentalOrder::getAutoReceiveAt, RentalOrder::getId)).getRecords();
        for (var candidate : due) {
            try {
                execute(null, OperationAction.ORDER_RECEIVE, candidate.getId(), () -> {
                    var order = findOrder(candidate.getId(), null, true);
                    var now = orders.currentTime();
                    if (order.getStatus() == OrderStatus.SHIPPED && !now.isBefore(order.getAutoReceiveAt())) {
                        receiveInTransaction(order, null, now);
                    }
                    return null;
                });
            } catch (RuntimeException exception) {
                log.error("自动确认收货失败，orderId={} exception={} stack={}", candidate.getId(),
                        exception.getClass().getName(), Arrays.toString(exception.getStackTrace()));
            }
        }
    }

    private void receiveInTransaction(RentalOrder order, Long customerId, LocalDateTime now) {
        boolean automatic = !now.isBefore(order.getAutoReceiveAt());
        var receivedAt = automatic ? order.getAutoReceiveAt() : now;
        order.setStatus(OrderStatus.RENTING);
        order.setReceivedAt(receivedAt);
        order.setReceiptSource(automatic ? ReceiptSource.SYSTEM : ReceiptSource.CUSTOMER);
        order.setReturnDueAt(receivedAt.plusDays(order.getRentalDays()));
        if (orders.update(order, Wrappers.<RentalOrder>lambdaUpdate().eq(RentalOrder::getId, order.getId())
                .eq(RentalOrder::getStatus, OrderStatus.SHIPPED).isNull(RentalOrder::getReceivedAt)) == 1) {
            recordState(order, OrderStatus.SHIPPED, automatic ? ActorKind.SYSTEM : ActorKind.CUSTOMER,
                    automatic ? null : customerId, customerId == null ? OperationSource.SCHEDULER : OperationSource.REQUEST,
                    automatic ? "到期自动确认收货" : "顾客确认收货", receivedAt, 0);
        }
    }

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    public OrderView submitReturn(long customerId, long authVersion, long orderId, TrackingRequest request) {
        return execute(customerId, OperationAction.ORDER_RETURN, orderId, () -> {
            var order = lockOwnedOrder(customerId, authVersion, orderId);
            if (order.getReturnSubmittedAt() != null) return view(order);
            requireStatus(order, OrderStatus.RENTING);
            var now = orders.currentTime();
            order.setStatus(OrderStatus.RETURNING);
            order.setReturnTracking(request.tracking());
            order.setReturnSubmittedAt(now);
            if (orders.update(order, Wrappers.<RentalOrder>lambdaUpdate().eq(RentalOrder::getId, orderId)
                    .eq(RentalOrder::getStatus, OrderStatus.RENTING).isNull(RentalOrder::getReturnSubmittedAt)) == 1) {
                recordState(order, OrderStatus.RENTING, customerId, "顾客提交整单归还", now, 0);
            }
            return view(orders.selectById(orderId));
        });
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public OrderView completeReturn(long adminId, long authVersion, long orderId) {
        return execute(ActorKind.ADMIN, adminId, OperationAction.ORDER_COMPLETE, orderId, () -> {
            var order = findOrder(orderId, null, true);
            accounts.checkSessionForOperation(adminId, authVersion);
            if (order.getCompletedAt() != null) return view(order);
            requireStatus(order, OrderStatus.RETURNING);
            var now = orders.currentTime();
            order.setStatus(OrderStatus.COMPLETED);
            order.setCompletedAt(now);
            order.setRefundResult(RefundResult.SUCCESS);
            order.setRefundAmount(order.getDepositAmount());
            order.setRefundedAt(now);
            if (orders.update(order, Wrappers.<RentalOrder>lambdaUpdate().eq(RentalOrder::getId, orderId)
                    .eq(RentalOrder::getStatus, OrderStatus.RETURNING).isNull(RentalOrder::getCompletedAt)) == 1) {
                inventory.release(items.selectByOrderId(orderId).stream().map(OrderItem::getGameId).toList());
                recordState(order, OrderStatus.RETURNING, ActorKind.ADMIN, adminId, OperationSource.REQUEST,
                        "管理员确认整单归还并模拟退还押金", now, -1);
            }
            return view(orders.selectById(orderId));
        });
    }

    private void requireStatus(RentalOrder order, OrderStatus expected) {
        if (order.getStatus() != expected) throw new BusinessException(ErrorCode.ORDER_STATE_CONFLICT);
    }

    private PageResult<OrderSummary> listOrders(Long customerId, OrderQuery query) {
        var now = orders.currentTime();
        var page = orders.selectPage(new Page<>(query.getPage(), query.getPageSize()),
                Wrappers.<RentalOrder>lambdaQuery().eq(customerId != null, RentalOrder::getCustomerId, customerId)
                        .eq(query.getStatus() != null, RentalOrder::getStatus, query.getStatus())
                        .apply(query.getOverdue() != null,
                                "(return_due_at IS NOT NULL AND COALESCE(return_submitted_at, {0}) > return_due_at) = {1}",
                                now, query.getOverdue())
                        .orderByDesc(RentalOrder::getCreatedAt, RentalOrder::getId));
        return PageResult.from(page, order -> OrderSummary.from(order, overdueDays(order, now)));
    }

    private OrderView cancelInTransaction(RentalOrder order, CancelReason reason, Long actorId, LocalDateTime now) {
        var previous = order.getStatus();
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(now);
        order.setCancelReason(reason);
        if (order.getPaymentResult() == PaymentResult.SUCCESS) {
            order.setRefundResult(RefundResult.SUCCESS);
            order.setRefundAmount(order.getRentAmount().add(order.getDepositAmount()));
            order.setRefundedAt(now);
        }
        if (orders.update(order, Wrappers.<RentalOrder>lambdaUpdate()
                .eq(RentalOrder::getId, order.getId()).eq(RentalOrder::getStatus, previous)
                .isNull(RentalOrder::getCancelledAt)) == 1) {
            inventory.release(items.selectByOrderId(order.getId()).stream().map(OrderItem::getGameId).toList());
            recordState(order, previous, actorId,
                    reason == CancelReason.PAYMENT_TIMEOUT ? "支付超时取消" : "顾客取消订单", now, -1);
        }
        return view(orders.selectById(order.getId()));
    }

    private RentalOrder lockOwnedOrder(long customerId, long authVersion, long orderId) {
        var order = findOrder(orderId, customerId, true);
        accounts.checkSessionForOperation(customerId, authVersion);
        return order;
    }

    private RentalOrder findOrder(long id, Long customerId, boolean lock) {
        var query = Wrappers.<RentalOrder>lambdaQuery().eq(RentalOrder::getId, id)
                .eq(customerId != null, RentalOrder::getCustomerId, customerId);
        if (lock) query.last("FOR UPDATE");
        var order = orders.selectOne(query);
        if (order == null) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return order;
    }

    private CheckoutConfirmation findConfirmation(long customerId, UUID key, boolean lock) {
        var query = Wrappers.<CheckoutConfirmation>lambdaQuery()
                .eq(CheckoutConfirmation::getCustomerId, customerId).eq(CheckoutConfirmation::getConfirmationKey, key);
        if (lock) query.last("FOR UPDATE");
        return confirmations.selectOne(query);
    }

    private CheckoutConfirmation requireConfirmation(long customerId, UUID key, boolean lock) {
        var confirmation = findConfirmation(customerId, key, lock);
        if (confirmation == null) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return confirmation;
    }

    private CheckoutConfirmation matching(CheckoutConfirmation confirmation, CheckoutRequestContent content) {
        if (!confirmation.getRequestContent().equals(content)) {
            throw new BusinessException(ErrorCode.CONFIRMATION_CONTENT_MISMATCH);
        }
        return confirmation;
    }

    private ConfirmationView confirmationView(CheckoutConfirmation confirmation) {
        var order = orders.selectOne(Wrappers.<RentalOrder>lambdaQuery()
                .select(RentalOrder::getId).eq(RentalOrder::getConfirmationId, confirmation.getId()));
        return new ConfirmationView(confirmation.getConfirmationKey(),
                CheckoutRequest.from(confirmation.getRequestContent()), order == null ? null : order.getId());
    }

    private OrderView view(RentalOrder order) {
        var previews = items.selectPreviews(List.of(order.getId())).stream()
                .map(cover -> new OrderGamePreview(cover.orderId(), cover.gameId(), cover.gameName(), catalog.thumbnailUrl(cover.coverUrl())))
                .toList();
        return OrderView.from(order, items.selectByOrderId(order.getId()), overdueDays(order, orders.currentTime()), previews);
    }

    private long overdueDays(RentalOrder order, LocalDateTime now) {
        var due = order.getReturnDueAt();
        var end = order.getReturnSubmittedAt() == null ? now : order.getReturnSubmittedAt();
        if (due == null || !end.isAfter(due)) return 0;
        long days = Duration.between(due, end).toDays();
        return due.plusDays(days).isBefore(end) ? days + 1 : days;
    }

    private TransactionTemplate transaction() {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setTimeout(transactionTimeoutSeconds);
        return transaction;
    }

    private <T> T execute(Long actorId, OperationAction action, Long orderId, Supplier<T> operation) {
        return execute(actorId == null ? ActorKind.SYSTEM : ActorKind.CUSTOMER, actorId, action, orderId, operation);
    }

    private <T> T execute(ActorKind actorKind, Long actorId, OperationAction action, Long orderId, Supplier<T> operation) {
        try {
            for (int attempt = 1; ; attempt++) {
                try {
                    return transaction().execute(status -> operation.get());
                } catch (CategoryChangedException | PessimisticLockingFailureException exception) {
                    // 仅重试明确已回滚的分类竞争、死锁和锁等待失败；不自动重试未知提交结果。
                    if (attempt >= transactionAttempts) {
                        throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "订单操作发生并发冲突，请稍后重试");
                    }
                }
            }
        } catch (RuntimeException exception) {
            // 此时业务事务已结束。失败记录独立提交，不把回滚前的部分写入记成成功。
            var code = exception instanceof BusinessException business ? business.getCode() : ErrorCode.INTERNAL_ERROR;
            transaction().executeWithoutResult(status -> logs.append(new OperationLogEntry(
                    actorKind, actorId,
                    actorId == null ? OperationSource.SCHEDULER : OperationSource.REQUEST, action,
                    EntityType.ORDER, orderId, exception instanceof BusinessException ? OperationResult.REJECTED : OperationResult.FAILED,
                    JsonNodeFactory.instance.objectNode().put("errorCode", code.name()), orders.currentTime())));
            throw exception;
        }
    }

    private void recordState(RentalOrder order, OrderStatus previous, Long actorId, String reason,
            LocalDateTime now, int stockDelta) {
        recordState(order, previous, actorId == null ? ActorKind.SYSTEM : ActorKind.CUSTOMER, actorId,
                actorId == null ? OperationSource.SCHEDULER : OperationSource.REQUEST, reason, now, stockDelta);
    }

    private void recordState(RentalOrder order, OrderStatus previous, ActorKind actorKind, Long actorId,
            OperationSource source, String reason, LocalDateTime now, int stockDelta) {
        var detail = JsonNodeFactory.instance.objectNode().put("from_status", previous == null ? null : previous.name())
                .put("to_status", order.getStatus().name()).put("reason", reason);
        if (stockDelta != 0) {
            var changes = detail.putArray("inventoryChanges");
            for (var item : items.selectByOrderId(order.getId())) {
                changes.addObject().put("gameId", item.getGameId().toString()).put("delta", stockDelta);
            }
        }
        if (order.getStatus() == OrderStatus.PENDING_SHIPMENT) {
            detail.put("paymentAmount", order.getRentAmount().add(order.getDepositAmount()).toPlainString())
                    .put("paymentResult", order.getPaymentResult().name());
        }
        if (order.getRefundResult() != null) {
            detail.put("refundAmount", order.getRefundAmount().toPlainString())
                    .put("refundResult", order.getRefundResult().name());
        }
        logs.append(new OperationLogEntry(actorKind, actorId, source,
                OperationAction.ORDER_STATE_CHANGED, EntityType.ORDER, order.getId(),
                OperationResult.SUCCESS, detail, now));
    }
}
