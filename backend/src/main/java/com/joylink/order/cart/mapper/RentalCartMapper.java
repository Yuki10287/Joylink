package com.joylink.order.cart.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.order.cart.mapper.model.RentableGameRow;
import com.joylink.order.cart.mapper.model.RentalCartRow;
import com.joylink.order.cart.model.RentalCart;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 租赁车持久化接口。
 *
 * AI 辅助：查询和写入边界经 Codex 协助整理，库存只读不在加入租赁车时扣减。
 */
@Mapper
public interface RentalCartMapper extends BaseMapper<RentalCart> {

    default RentalCart findCartByUserId(long userId) {
        return selectOne(Wrappers.<RentalCart>lambdaQuery().eq(RentalCart::getUserId, userId));
    }

    List<RentalCartRow> findCartItems(@Param("userId") long userId);

    RentableGameRow findRentableGameById(@Param("gameId") long gameId);

    int countCartItem(@Param("cartId") long cartId, @Param("gameId") long gameId);

    default int updateRentalDays(long cartId, long userId, int rentalDays) {
        return update(null, Wrappers.<RentalCart>lambdaUpdate().eq(RentalCart::getId, cartId)
                .eq(RentalCart::getUserId, userId).set(RentalCart::getRentalDays, rentalDays));
    }

    int insertCartItem(@Param("cartId") long cartId, @Param("gameId") long gameId);

    int deleteCartItem(@Param("cartId") long cartId, @Param("gameId") long gameId);
}
