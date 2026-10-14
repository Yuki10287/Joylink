package com.joylink.account.address.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 顾客保存的收货地址。
 *
 * AI 辅助：字段映射骨架经 Codex 协助整理，字段范围按 user_address 表复核；地址
 * 只通过当前登录用户的 user_id 访问。
 */
@TableName(value = "user_address", autoResultMap = true)
@Getter
@Setter
public class UserAddress {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String receiverName;
    private String phone;
    private String province;
    private String city;
    private String district;
    private String detail;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String postalCode;
    private Boolean isDefault;
    private java.time.LocalDateTime createdAt;
}
