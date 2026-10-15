package com.joylink.order.mapper;

import com.joylink.order.entity.OrderItem;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 联合主键使用普通 MyBatis 映射；订单明细只插入和读取固定快照。 */
@Mapper
public interface OrderItemMapper {
    @Insert("""
            INSERT INTO order_item (order_id, game_id, game_name_snapshot, daily_rent_snapshot, deposit_snapshot)
            VALUES (#{orderId}, #{gameId}, #{gameNameSnapshot}, #{dailyRentSnapshot}, #{depositSnapshot})
            """)
    int insert(OrderItem item);

    @Select("""
            SELECT order_id, game_id, game_name_snapshot, daily_rent_snapshot, deposit_snapshot
            FROM order_item WHERE order_id = #{orderId} AND game_id = #{gameId}
            """)
    OrderItem selectByKey(@Param("orderId") long orderId, @Param("gameId") long gameId);

    @Select("""
            SELECT order_id, game_id, game_name_snapshot, daily_rent_snapshot, deposit_snapshot
            FROM order_item WHERE order_id = #{orderId} ORDER BY game_id
            """)
    List<OrderItem> selectByOrderId(@Param("orderId") long orderId);
}
