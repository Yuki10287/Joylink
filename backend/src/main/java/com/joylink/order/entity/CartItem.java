package com.joylink.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/** cart_item 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "cart_item", autoResultMap = true)
public class CartItem {
    private Long customerId;

    private Long gameId;
}
