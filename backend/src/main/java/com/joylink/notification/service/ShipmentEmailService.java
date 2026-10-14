package com.joylink.notification.service;

import com.joylink.notification.dto.EmailDeliveryResponse;
import com.joylink.notification.mapper.ShipmentEmailMapper;
import com.joylink.notification.model.ShipmentEmail;
import jakarta.mail.internet.InternetAddress;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ShipmentEmailService {
    private final ShipmentEmailMapper mapper;
    private final ObjectProvider<JavaMailSender> senders;
    private final String from;

    public ShipmentEmailService(ShipmentEmailMapper mapper, ObjectProvider<JavaMailSender> senders,
            @Value("${joylink.mail.from:}") String from) {
        this.mapper = mapper;
        this.senders = senders;
        this.from = from;
    }

    @Transactional(readOnly = true)
    public EmailDeliveryResponse get(long orderId) {
        return EmailDeliveryResponse.from(require(mapper.find(orderId)), configured());
    }

    @Transactional
    public EmailDeliveryResponse send(long orderId) {
        // 同一邮件的并发请求串行处理。SMTP 与数据库无法组成原子事务，不能承诺绝对只投递一次。
        ShipmentEmail email = require(mapper.lock(orderId));
        boolean configured = configured();
        if ("SENT".equals(email.status()) || !configured) {
            return EmailDeliveryResponse.from(email, configured);
        }
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email.recipient());
        message.setSubject(email.subject());
        message.setText("您的 JoyLink 订单 " + email.orderNo() + " 已发货。\n物流公司："
                + email.carrier() + "\n物流单号：" + email.trackingNo()
                + "\n请收到卡带后在平台确认收货。租期从确认收货时开始计算。\n此邮件为订单通知，请勿直接回复。");
        String status = "SENT";
        String error = null;
        try {
            senders.getObject().send(message);
        } catch (MailException exception) {
            status = "FAILED";
            // 不保存 SMTP 原始异常：其中可能包含账号、服务器信息或其他敏感数据。
            error = "SMTP_SEND_FAILED";
        }
        if (mapper.recordAttempt(email.id(), status, error) != 1) {
            throw new IllegalStateException("Email attempt write count mismatch");
        }
        return EmailDeliveryResponse.from(require(mapper.find(orderId)), true);
    }

    private boolean configured() {
        if (senders.getIfAvailable() == null || from.isBlank() || from.contains("\r") || from.contains("\n")) return false;
        try {
            new InternetAddress(from, true).validate();
            return true;
        } catch (jakarta.mail.internet.AddressException exception) {
            return false;
        }
    }

    private ShipmentEmail require(ShipmentEmail email) {
        if (email == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shipment email not found");
        return email;
    }
}
