package com.joylink.order.cart.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.joylink.order.cart.mapper.model.RentableGameRow;
import com.joylink.order.cart.mapper.model.RentalCartRow;
import com.joylink.order.cart.model.RentalCart;

/**
 * 租赁车持久化接口。
 *
 * AI 辅助：查询和写入边界经 Codex 协助整理，库存只读不在加入租赁车时扣减。
 */
@Mapper
public interface RentalCartMapper {

    RentalCart findCartByUserId(@Param("userId") long userId);

    List<RentalCartRow> findCartItems(@Param("userId") long userId);

    RentableGameRow findRentableGameById(@Param("gameId") long gameId);

    int countCartItem(@Param("cartId") long cartId, @Param("gameId") long gameId);

    int insertCart(RentalCart cart);

    int updateRentalDays(@Param("cartId") long cartId, @Param("userId") long userId,
            @Param("rentalDays") int rentalDays);

    int insertCartItem(@Param("cartId") long cartId, @Param("gameId") long gameId);

    int deleteCartItem(@Param("cartId") long cartId, @Param("gameId") long gameId);
}
