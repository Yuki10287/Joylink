package com.joylink.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joylink.order.cart.model.RentalCart;
import com.joylink.order.mapper.model.OrderAddressRow;
import com.joylink.order.mapper.model.OrderCreationItemRow;
import com.joylink.order.model.OrderItemSnapshot;
import com.joylink.order.model.OrderStatusHistory;
import com.joylink.order.model.RentalOrder;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 订单创建与当前用户订单读取的持久化边界。 */
@Mapper
public interface RentalOrderMapper extends BaseMapper<RentalOrder> {

    RentalCart findCartByUserIdForUpdate(@Param("userId") long userId);

    List<OrderCreationItemRow> findCartItemsForOrder(@Param("cartId") long cartId,
            @Param("userId") long userId);

    OrderAddressRow findAddressByIdAndUserId(@Param("addressId") long addressId,
            @Param("userId") long userId);

    default int insertOrder(RentalOrder order) { return insert(order); }

    int insertShippingAddress(@Param("orderId") long orderId,
            @Param("address") OrderAddressRow address);

    int insertOrderItem(OrderItemSnapshot item);

    int insertInitialStatusHistory(@Param("orderId") long orderId,
            @Param("userId") long userId,
            @Param("reason") String reason);

    int deleteCartItemsByIds(@Param("cartItemIds") List<Long> cartItemIds,
            @Param("cartId") long cartId);

    default List<RentalOrder> findOrdersByUserId(long userId, long offset, int size) {
        return selectPage(new Page<RentalOrder>(offset / size + 1, size, false),
                Wrappers.<RentalOrder>lambdaQuery().eq(RentalOrder::getUserId, userId)
                        .orderByDesc(RentalOrder::getCreatedAt, RentalOrder::getId)).getRecords();
    }

    default long countOrdersByUserId(long userId) {
        return selectCount(Wrappers.<RentalOrder>lambdaQuery().eq(RentalOrder::getUserId, userId));
    }

    default RentalOrder findOrderByIdAndUserId(long orderId, long userId) {
        return selectOne(Wrappers.<RentalOrder>lambdaQuery().eq(RentalOrder::getId, orderId)
                .eq(RentalOrder::getUserId, userId));
    }

    RentalOrder lockOwnedOrder(@Param("orderId") long orderId, @Param("userId") long userId);

    int confirmReceipt(@Param("orderId") long orderId, @Param("userId") long userId);

    int insertReceiptHistory(@Param("orderId") long orderId, @Param("userId") long userId);

    OrderAddressRow findShippingAddressByOrderId(@Param("orderId") long orderId);

    List<OrderItemSnapshot> findOrderItems(@Param("orderId") long orderId);

    List<OrderStatusHistory> findOrderStatusHistory(@Param("orderId") long orderId);
}
