package com.joylink.order.mapper;

import com.joylink.order.entity.OrderItem;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 联合主键显式绑定；明细是固定快照，不提供修改或删除接口。 */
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
    OrderItem selectByKey(@Param("orderId") Long orderId, @Param("gameId") Long gameId);

    @Select("""
            SELECT order_id, game_id, game_name_snapshot, daily_rent_snapshot, deposit_snapshot
            FROM order_item WHERE order_id = #{orderId} ORDER BY game_id
            """)
    List<OrderItem> selectByOrderId(@Param("orderId") Long orderId);
}
