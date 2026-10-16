package com.joylink.order.mapper;

import com.joylink.order.dto.GameRentalCount;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.enums.PaymentResult;
import java.math.BigDecimal;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 金额聚合和明细分组关联查询保留 SQL，避免在 Service 中拼接聚合表达式。 */
@Mapper
public interface OrderStatisticsMapper {
    @Select("""
            SELECT COALESCE(SUM(rent_amount), 0)
            FROM rental_order WHERE payment_result = #{paymentResult} AND status != #{excludedStatus}
            """)
    BigDecimal sumRentIncome(@Param("paymentResult") PaymentResult paymentResult,
            @Param("excludedStatus") OrderStatus excludedStatus);

    @Select("""
            SELECT rentals.game_id, latest.game_name_snapshot AS game_name, rentals.rental_count
            FROM (
                SELECT item.game_id, COUNT(*) AS rental_count, MAX(item.order_id) AS latest_order_id
                FROM order_item item JOIN rental_order orders ON orders.id = item.order_id
                WHERE orders.payment_result = #{paymentResult} AND orders.status != #{excludedStatus}
                GROUP BY item.game_id
            ) rentals
            JOIN order_item latest ON latest.order_id = rentals.latest_order_id AND latest.game_id = rentals.game_id
            ORDER BY rentals.game_id
            """)
    List<GameRentalCount> countGameRentals(@Param("paymentResult") PaymentResult paymentResult,
            @Param("excludedStatus") OrderStatus excludedStatus);
}
