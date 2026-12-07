package com.joylink.order.service;

import com.joylink.order.dto.CheckoutRequest;
import com.joylink.order.dto.ConfirmationView;
import com.joylink.order.dto.CreateOrderRequest;
import com.joylink.order.dto.OrderListItem;
import com.joylink.order.dto.OrderQuery;
import com.joylink.order.dto.AdminOrderQuery;
import com.joylink.order.dto.OrderView;
import com.joylink.order.dto.TrackingRequest;
import com.joylink.shared.web.response.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public interface OrderService {
    ConfirmationView confirm(long customerId, long authVersion, @NotNull UUID key, @Valid CheckoutRequest request);
    ConfirmationView getConfirmation(long customerId, @NotNull UUID key);
    OrderView create(long customerId, long authVersion, @Valid CreateOrderRequest request);
    OrderView pay(long customerId, long authVersion, long orderId);
    OrderView cancel(long customerId, long authVersion, long orderId);
    PageResult<OrderListItem> list(long customerId, @Valid OrderQuery query);
    OrderView get(long customerId, long orderId);
    PageResult<OrderListItem> listForAdmin(@Valid AdminOrderQuery query);
    OrderView getForAdmin(long orderId);
    void cancelExpiredOrders();
    OrderView ship(long adminId, long authVersion, long orderId, @NotNull @Valid TrackingRequest request);
    OrderView receive(long customerId, long authVersion, long orderId);
    OrderView submitReturn(long customerId, long authVersion, long orderId, @NotNull @Valid TrackingRequest request);
    OrderView completeReturn(long adminId, long authVersion, long orderId);
    void receiveDueOrders();
}
