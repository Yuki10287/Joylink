package com.joylink.notification.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.joylink.notification.enums.NoticeState;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** shipment_notice 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "shipment_notice", autoResultMap = true)
public class ShipmentNotice {
    @TableId(type = IdType.INPUT)
    private Long orderId;

    private String recipientEmail;

    private String messageId;

    private String subject;

    private String body;

    private LocalDateTime createdAt;

    private Integer roundNo;

    private Integer attemptNo;

    private NoticeState state;

    private LocalDateTime nextAttemptAt;
}
