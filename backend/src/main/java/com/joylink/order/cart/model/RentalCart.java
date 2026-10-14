package com.joylink.order.cart.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 租赁车数据库记录。
 *
 * AI 辅助：实体字段骨架经 Codex 协助整理，并按 rental_cart 表字段复核。
 */
@TableName(value = "rental_cart", autoResultMap = true)
@Getter
@Setter
public class RentalCart {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Integer rentalDays;
}
