package com.joylink.account.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/** address 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "address", autoResultMap = true)
public class Address {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long customerId;

    private String recipientName;

    private String phone;

    private String addressText;

    private Boolean isDefault = false;
}
