package com.joylink.order.mapper;

import com.joylink.order.entity.CartItem;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 联合主键不适用于 BaseMapper 的单列 ID 方法，所有单行操作同时限定两列。 */
@Mapper
public interface CartItemMapper {
    @Insert("INSERT INTO cart_item (customer_id, game_id) VALUES (#{customerId}, #{gameId})")
    int insert(CartItem item);

    @Select("SELECT customer_id, game_id FROM cart_item WHERE customer_id = #{customerId} AND game_id = #{gameId}")
    CartItem selectByKey(@Param("customerId") Long customerId, @Param("gameId") Long gameId);

    @Select("SELECT customer_id, game_id FROM cart_item WHERE customer_id = #{customerId} ORDER BY game_id")
    List<CartItem> selectByCustomerId(@Param("customerId") Long customerId);

    @Delete("DELETE FROM cart_item WHERE customer_id = #{customerId} AND game_id = #{gameId}")
    int deleteByKey(@Param("customerId") Long customerId, @Param("gameId") Long gameId);
}
