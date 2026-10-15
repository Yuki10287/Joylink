package com.joylink.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.joylink.order.entity.CartItem;
import org.apache.ibatis.annotations.Mapper;

/** 不使用单列 ID 方法；单条查询和删除通过 Wrapper 同时限定顾客与游戏编号。 */
@Mapper
public interface CartItemMapper extends BaseMapper<CartItem> {
}
