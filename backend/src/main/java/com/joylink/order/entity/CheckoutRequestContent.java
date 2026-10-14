package com.joylink.order.entity;

import java.util.List;

/** 确认时绑定的内容；业务层负责拒绝重复游戏、排序和校验租期，价格与地址文本另取快照。 */
public record CheckoutRequestContent(List<Long> gameIds, Integer rentalDays, Long addressId) {
}
