package com.joylink.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.joylink.shared.UuidBinaryTypeHandler;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** checkout_confirmation 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "checkout_confirmation", autoResultMap = true)
public class CheckoutConfirmation {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long customerId;

    @TableField(typeHandler = UuidBinaryTypeHandler.class)
    private UUID confirmationKey;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private CheckoutRequestContent requestContent;

    private LocalDateTime createdAt;
}
