package com.joylink.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/** rental_cart 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "rental_cart", autoResultMap = true)
public class RentalCart {
    @TableId(type = IdType.INPUT)
    private Long customerId;

    private Integer rentalDays;
}
