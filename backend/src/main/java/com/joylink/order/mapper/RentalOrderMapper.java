package com.joylink.order.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.joylink.order.cart.model.RentalCart;
import com.joylink.order.mapper.model.OrderAddressRow;
import com.joylink.order.mapper.model.OrderCreationItemRow;
import com.joylink.order.model.OrderItemSnapshot;
import com.joylink.order.model.OrderStatusHistory;
import com.joylink.order.model.RentalOrder;

/** 订单创建与当前用户订单读取的持久化边界。 */
@Mapper
public interface RentalOrderMapper {

    RentalCart findCartByUserIdForUpdate(@Param("userId") long userId);

    List<OrderCreationItemRow> findCartItemsForOrder(@Param("cartId") long cartId,
            @Param("userId") long userId);

    OrderAddressRow findAddressByIdAndUserId(@Param("addressId") long addressId,
            @Param("userId") long userId);

    int insertOrder(RentalOrder order);

    int insertShippingAddress(@Param("orderId") long orderId,
            @Param("address") OrderAddressRow address);

    int insertOrderItem(OrderItemSnapshot item);

    int insertInitialStatusHistory(@Param("orderId") long orderId,
            @Param("userId") long userId,
            @Param("reason") String reason);

    int deleteCartItemsByIds(@Param("cartItemIds") List<Long> cartItemIds,
            @Param("cartId") long cartId);

    List<RentalOrder> findOrdersByUserId(@Param("userId") long userId,
            @Param("offset") long offset, @Param("size") int size);

    long countOrdersByUserId(@Param("userId") long userId);

    RentalOrder findOrderByIdAndUserId(@Param("orderId") long orderId,
            @Param("userId") long userId);

    RentalOrder lockOwnedOrder(@Param("orderId") long orderId, @Param("userId") long userId);

    int confirmReceipt(@Param("orderId") long orderId, @Param("userId") long userId);

    int insertReceiptHistory(@Param("orderId") long orderId, @Param("userId") long userId);

    OrderAddressRow findShippingAddressByOrderId(@Param("orderId") long orderId);

    List<OrderItemSnapshot> findOrderItems(@Param("orderId") long orderId);

    List<OrderStatusHistory> findOrderStatusHistory(@Param("orderId") long orderId);
}
