package com.joylink.order.cart.model;

import com.baomidou.mybatisplus.annotation.*;

/**
 * 租赁车数据库记录。
 *
 * AI 辅助：实体字段骨架经 Codex 协助整理，并按 rental_cart 表字段复核。
 */
@TableName(value = "rental_cart", autoResultMap = true)
public class RentalCart {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Integer rentalDays;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Integer getRentalDays() {
        return rentalDays;
    }

    public void setRentalDays(Integer rentalDays) {
        this.rentalDays = rentalDays;
    }
}
