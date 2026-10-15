package com.joylink.notification.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.joylink.notification.enums.MailAttemptState;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** mail_attempt 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "mail_attempt", autoResultMap = true)
public class MailAttempt {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long noticeOrderId;

    private String requestKey;

    private String platformMessageId;

    private MailAttemptState state;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private String failureReason;
}
