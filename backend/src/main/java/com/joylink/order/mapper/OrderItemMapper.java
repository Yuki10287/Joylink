package com.joylink.order.mapper;

import com.joylink.order.entity.OrderItem;
import com.joylink.order.dto.OrderGamePreview;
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

    /** 只读联表：批量读取当前已授权订单页的卡带快照与封面，避免逐单、逐游戏请求。 */
    @Select("""
            <script>
            SELECT i.order_id, i.game_id, i.game_name_snapshot AS game_name, g.cover_url
            FROM order_item i JOIN game g ON g.id = i.game_id
            WHERE i.order_id IN
            <foreach collection="orderIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            ORDER BY i.order_id, i.game_id
            </script>
            """)
    List<OrderGamePreview> selectPreviews(@Param("orderIds") List<Long> orderIds);
}
