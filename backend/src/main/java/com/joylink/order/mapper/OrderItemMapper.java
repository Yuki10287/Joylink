package com.joylink.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.joylink.order.entity.OrderItem;
import org.apache.ibatis.annotations.Mapper;

/** 单条查询通过 Wrapper 同时限定订单与游戏编号；订单业务只插入和读取固定快照。 */
@Mapper
public interface OrderItemMapper extends BaseMapper<OrderItem> {
}
