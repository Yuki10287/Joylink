package com.joylink.order.service.impl;

import com.joylink.catalog.model.ShelfStatus;
import com.joylink.order.cart.model.RentalCart;
import com.joylink.order.dto.OrderAddressResponse;
import com.joylink.order.dto.OrderItemResponse;
import com.joylink.order.dto.OrderPage;
import com.joylink.order.dto.OrderResponse;
import com.joylink.order.dto.OrderStatusHistoryResponse;
import com.joylink.order.dto.OrderSummary;
import com.joylink.order.exception.EmptyCartException;
import com.joylink.order.exception.InvalidOrderRequestException;
import com.joylink.order.exception.OrderAddressNotFoundException;
import com.joylink.order.exception.OrderGameNotRentableException;
import com.joylink.order.exception.OrderNotFoundException;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.mapper.model.OrderAddressRow;
import com.joylink.order.mapper.model.OrderCreationItemRow;
import com.joylink.order.model.OrderItemSnapshot;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.model.OrderStatusHistory;
import com.joylink.order.model.RentalOrder;
import com.joylink.order.service.OrderNumberGenerator;
import com.joylink.order.service.RentalOrderService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 当前顾客的订单创建、查询及确认收货。 */
@Service
public class RentalOrderServiceImpl implements RentalOrderService {

    private static final String HISTORY_REASON = "顾客提交订单";
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final int[] SUPPORTED_DAYS = {3, 7, 14};
    private static final int MAX_ORDER_NUMBER_ATTEMPTS = 3;

    private final RentalOrderMapper mapper;
    private final OrderNumberGenerator orderNumberGenerator;

    public RentalOrderServiceImpl(RentalOrderMapper mapper, OrderNumberGenerator orderNumberGenerator) {
        this.mapper = mapper;
        this.orderNumberGenerator = orderNumberGenerator;
    }

    @Transactional
    public OrderResponse create(long userId, long addressId) {
        requirePositiveUserId(userId);
        if (addressId <= 0) {
            throw new OrderAddressNotFoundException();
        }

        // 锁住当前用户的购物车行，第二个并发建单会在清理后读到空车。
        RentalCart cart = mapper.findCartByUserIdForUpdate(userId);
        if (cart == null) {
            throw new EmptyCartException();
        }
        List<OrderCreationItemRow> rows = mapper.findCartItemsForOrder(cart.getId(), userId);
        if (rows == null || rows.isEmpty()) {
            throw new EmptyCartException();
        }

        OrderAddressRow address = mapper.findAddressByIdAndUserId(addressId, userId);
        if (address == null) {
            throw new OrderAddressNotFoundException();
        }

        int rentalDays = validateRentalDays(cart.getRentalDays());
        List<OrderItemSnapshot> snapshots = rows.stream()
                .map(row -> snapshot(row, rentalDays))
                .toList();

        BigDecimal rentAmount = snapshots.stream()
                .map(OrderItemSnapshot::getRentSubtotal)
                .reduce(ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal depositAmount = snapshots.stream()
                .map(OrderItemSnapshot::getDeposit)
                .reduce(ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        RentalOrder order = new RentalOrder();
        order.setUserId(userId);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setRentalDays(rentalDays);
        order.setRentAmount(rentAmount);
        order.setDepositAmount(depositAmount);
        order.setPayableAmount(rentAmount.add(depositAmount).setScale(2, RoundingMode.HALF_UP));
        insertOrderWithUniqueNumber(order);

        mapper.insertShippingAddress(order.getId(), address);
        for (OrderItemSnapshot snapshot : snapshots) {
            snapshot.setOrderId(order.getId());
            mapper.insertOrderItem(snapshot);
        }
        mapper.insertInitialStatusHistory(order.getId(), userId, HISTORY_REASON);

        // 只删除本次已快照的条目，避免并发加入的新条目被误删；购物车本身及租期保留。
        mapper.deleteCartItemsByIds(rows.stream().map(OrderCreationItemRow::getItemId).toList(),
                cart.getId());
        return getById(userId, order.getId());
    }

    @Transactional(readOnly = true)
    public OrderPage list(long userId, int page, int size) {
        requirePositiveUserId(userId);
        if (page < 1 || size < 1 || size > 50) {
            throw new InvalidOrderRequestException();
        }
        long offset = ((long) page - 1) * size;
        var orders = mapper.findOrdersByUserId(userId, offset, size);
        return new OrderPage(orders.stream()
                .map(OrderSummary::from).toList(),
                mapper.countOrdersByUserId(userId), page, size);
    }

    @Transactional(readOnly = true)
    public OrderResponse getById(long userId, long orderId) {
        requirePositiveUserId(userId);
        if (orderId <= 0) {
            throw new OrderNotFoundException();
        }
        RentalOrder order = mapper.findOrderByIdAndUserId(orderId, userId);
        if (order == null) {
            throw new OrderNotFoundException();
        }
        return toResponse(order,
                mapper.findShippingAddressByOrderId(orderId),
                mapper.findOrderItems(orderId),
                mapper.findOrderStatusHistory(orderId));
    }

    @Transactional
    public OrderResponse confirmReceipt(long userId, long orderId) {
        requirePositiveUserId(userId);
        RentalOrder order = mapper.lockOwnedOrder(orderId, userId);
        if (order == null) throw new OrderNotFoundException();
        // 重复确认只读取原有租期；不修改时间、库存或历史。
        if (OrderStatus.RENTING.equals(order.getStatus())) return getById(userId, orderId);
        if (!OrderStatus.SHIPPED.equals(order.getStatus())) {
            throw new com.joylink.order.exception.ReceiptStateException();
        }
        if (mapper.confirmReceipt(orderId, userId) != 1 || mapper.insertReceiptHistory(orderId, userId) != 1) {
            throw new IllegalStateException("Receipt transaction write count mismatch");
        }
        return getById(userId, orderId);
    }

    private OrderItemSnapshot snapshot(OrderCreationItemRow row, int rentalDays) {
        if (row == null || row.getGameId() == null
                || !ShelfStatus.ON_SHELF.equals(row.getShelfStatus())
                || row.getDeletedAt() != null
                || !Boolean.TRUE.equals(row.getCategoryEnabled())
                || row.getDailyRent() == null || row.getDeposit() == null) {
            throw new OrderGameNotRentableException();
        }
        OrderItemSnapshot item = new OrderItemSnapshot();
        item.setGameId(row.getGameId());
        item.setGameName(row.getGameName());
        item.setDailyRent(money(row.getDailyRent()));
        item.setDeposit(money(row.getDeposit()));
        item.setRentSubtotal(money(row.getDailyRent()
                .multiply(BigDecimal.valueOf(rentalDays))));
        return item;
    }

    private void insertOrderWithUniqueNumber(RentalOrder order) {
        DuplicateKeyException last = null;
        for (int attempt = 0; attempt < MAX_ORDER_NUMBER_ATTEMPTS; attempt++) {
            order.setOrderNo(orderNumberGenerator.generate());
            try {
                mapper.insertOrder(order);
                return;
            } catch (DuplicateKeyException exception) {
                last = exception;
            }
        }
        throw last;
    }

    private int validateRentalDays(Integer rentalDays) {
        if (rentalDays == null) {
            throw new InvalidOrderRequestException();
        }
        for (int supported : SUPPORTED_DAYS) {
            if (supported == rentalDays) {
                return rentalDays;
            }
        }
        throw new InvalidOrderRequestException();
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private OrderResponse toResponse(RentalOrder order, OrderAddressRow address,
            List<OrderItemSnapshot> items, List<OrderStatusHistory> history) {
        List<OrderItemResponse> itemResponses = items == null ? List.of() : items.stream()
                .map(item -> new OrderItemResponse(item.getGameId(), item.getGameName(),
                        money(item.getDailyRent()), money(item.getDeposit()),
                        money(item.getRentSubtotal())))
                .toList();
        OrderAddressResponse addressResponse = address == null ? null : new OrderAddressResponse(
                address.getReceiverName(), address.getPhone(), address.getProvince(),
                address.getCity(), address.getDistrict(), address.getDetail(),
                address.getPostalCode());
        List<OrderStatusHistoryResponse> historyResponses = history == null ? List.of() : history.stream()
                .map(item -> new OrderStatusHistoryResponse(item.getId(), item.getFromStatus(),
                        item.getToStatus(), item.getOperatorType(), item.getReason(), item.getCreatedAt()))
                .toList();
        return new OrderResponse(order.getId(), order.getOrderNo(), order.getStatus(),
                order.getRentalDays(), money(order.getRentAmount()), money(order.getDepositAmount()),
                money(order.getPayableAmount()), order.getCreatedAt(), addressResponse,
                itemResponses, historyResponses, order.getShippedAt() == null ? null :
                    new com.joylink.order.dto.ShipmentResponse(order.getOutboundCarrier(),
                            order.getOutboundTrackingNo(), order.getShippedAt()),
                order.getReceivedAt(), order.getReturnDueAt());
    }

    private void requirePositiveUserId(long userId) {
        if (userId <= 0) {
            throw new com.joylink.order.exception.OrderUnauthenticatedException();
        }
    }
}
