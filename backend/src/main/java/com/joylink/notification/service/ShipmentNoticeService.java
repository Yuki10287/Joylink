package com.joylink.notification.service;

import com.joylink.notification.dto.MailAttemptQuery;
import com.joylink.notification.dto.MailAttemptView;
import com.joylink.notification.dto.ShipmentNoticeView;
import com.joylink.shared.web.response.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

public interface ShipmentNoticeService {
    /** 加入首次发货事务，固定邮件内容并返回首条发送请求编号。 */
    long register(@Positive long orderId, @NotBlank @Email String email, @NotBlank String tracking,
                  @NotNull LocalDateTime shippedAt);

    /** 仅在发货事务提交、事务资源释放后调用一次。 */
    void submitInitial(@Positive long attemptId);

    ShipmentNoticeView get(long orderId);

    PageResult<MailAttemptView> listAttempts(long orderId, @NotNull @Valid MailAttemptQuery query);

    MailAttemptView verify(long adminId, long orderId, long attemptId);

    MailAttemptView retry(long adminId, long orderId, long failedAttemptId);
}
