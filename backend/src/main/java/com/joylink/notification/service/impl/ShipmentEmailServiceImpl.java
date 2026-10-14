package com.joylink.notification.service.impl;

import com.joylink.notification.dto.EmailDeliveryResponse;
import com.joylink.notification.exception.ShipmentEmailNotFoundException;
import com.joylink.notification.mapper.ShipmentEmailMapper;
import com.joylink.notification.model.*;
import com.joylink.notification.service.ShipmentEmailService;
import jakarta.mail.internet.InternetAddress;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ShipmentEmailServiceImpl implements ShipmentEmailService {
    private final ShipmentEmailMapper mapper;
    private final ObjectProvider<JavaMailSender> senders;
    private final String from;
    private final TransactionTemplate transactions;
    // Fixed stripes have bounded memory and no lock-removal race. Deployment is single-instance.
    private final Object[] locks = IntStream.range(0, 64).mapToObj(i -> new Object()).toArray();
    // If SMTP finishes but result commit fails, an explicit retry first persists that outcome.
    // Process death in this window remains inherently ambiguous without a provider idempotency key.
    private final ConcurrentHashMap<Long, Attempt> pendingResults = new ConcurrentHashMap<>();

    public ShipmentEmailServiceImpl(ShipmentEmailMapper mapper, ObjectProvider<JavaMailSender> senders,
            @Value("${joylink.mail.from:}") String from, PlatformTransactionManager manager) {
        this.mapper = mapper; this.senders = senders; this.from = from;
        transactions = new TransactionTemplate(manager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void queue(long orderId, String recipient, String subject) {
        if (mapper.queue(orderId, recipient, subject, EmailType.SHIPMENT_CONFIRMATION, EmailStatus.PENDING) != 1)
            throw new IllegalStateException("Email queue write count mismatch");
    }

    @Transactional(readOnly = true)
    public EmailDeliveryResponse get(long orderId) {
        return EmailDeliveryResponse.from(require(mapper.find(orderId)), configured());
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public EmailDeliveryResponse send(long orderId, ShipmentDetails details) {
        synchronized (locks[Math.floorMod(Long.hashCode(orderId), locks.length)]) {
            persistPending(orderId);
            ShipmentEmail email = transactions.execute(status -> require(mapper.find(orderId)));
            boolean configured = configured();
            if (email.status() == EmailStatus.SENT || !configured) return EmailDeliveryResponse.from(email, configured);
            var message = new SimpleMailMessage();
            message.setFrom(from); message.setTo(email.recipient()); message.setSubject(email.subject());
            message.setText("您的 JoyLink 订单 " + details.orderNo() + " 已发货。\n物流公司："
                    + details.carrier() + "\n物流单号：" + details.trackingNo()
                    + "\n请收到卡带后在平台确认收货。租期从确认收货时开始计算。\n此邮件为订单通知，请勿直接回复。");
            Attempt outcome;
            try {
                senders.getObject().send(message);
                outcome = new Attempt(email.id(), email.attemptCount(), EmailStatus.SENT, null);
            } catch (MailException exception) {
                outcome = new Attempt(email.id(), email.attemptCount(), EmailStatus.FAILED, EmailError.SMTP_SEND_FAILED);
            }
            pendingResults.put(orderId, outcome);
            persistPending(orderId);
            return EmailDeliveryResponse.from(transactions.execute(status -> require(mapper.find(orderId))), true);
        }
    }

    private void persistPending(long orderId) {
        Attempt pending = pendingResults.get(orderId);
        if (pending == null) return;
        transactions.executeWithoutResult(status -> {
            ShipmentEmail current = require(mapper.find(orderId));
            if (current.status() == EmailStatus.SENT) return;
            // Commit may have succeeded even if the JDBC commit response was lost.
            if (current.attemptCount() == pending.previousCount() + 1
                    && current.status() == pending.status() && current.lastError() == pending.error()) return;
            if (mapper.recordAttempt(pending.id(), pending.status(), pending.error(), pending.previousCount()) != 1)
                throw new IllegalStateException("Email attempt write count mismatch");
        });
        pendingResults.remove(orderId);
    }

    private boolean configured() {
        if (senders.getIfAvailable() == null || from.isBlank() || from.contains("\r") || from.contains("\n")) return false;
        try { new InternetAddress(from, true).validate(); return true; }
        catch (jakarta.mail.internet.AddressException exception) { return false; }
    }
    private ShipmentEmail require(ShipmentEmail email) {
        if (email == null) throw new ShipmentEmailNotFoundException();
        return email;
    }
    private record Attempt(long id, int previousCount, EmailStatus status, EmailError error) {}
}
