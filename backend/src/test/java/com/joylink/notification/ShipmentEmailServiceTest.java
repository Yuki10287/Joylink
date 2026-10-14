package com.joylink.notification;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.joylink.notification.mapper.ShipmentEmailMapper;
import com.joylink.notification.model.ShipmentEmail;
import com.joylink.notification.service.ShipmentEmailService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class ShipmentEmailServiceTest {
    ShipmentEmailMapper mapper = mock(ShipmentEmailMapper.class);
    AtomicReference<ShipmentEmail> saved = new AtomicReference<>(new ShipmentEmail(1,101,"customer@example.com",
            "JoyLink 发货通知", "PENDING",0,null,null,"TEST-101","测试物流","DEMO-101"));

    ShipmentEmailService service(JavaMailSender sender, String from) {
        var factory = new DefaultListableBeanFactory();
        if (sender != null) factory.registerSingleton("sender",sender);
        when(mapper.lock(101)).thenAnswer(x -> saved.get());
        when(mapper.find(101)).thenAnswer(x -> saved.get());
        when(mapper.recordAttempt(eq(1L),anyString(),nullable(String.class))).thenAnswer(x -> {
            var old = saved.get();
            String status = x.getArgument(1);
            saved.set(new ShipmentEmail(1,101,old.recipient(),old.subject(),status,old.attemptCount()+1,
                    x.getArgument(2), status.equals("SENT") ? LocalDateTime.now() : null,
                    old.orderNo(),old.carrier(),old.trackingNo()));
            return 1;
        });
        return new ShipmentEmailService(mapper, factory.getBeanProvider(JavaMailSender.class),from);
    }

    JavaMailSenderImpl sender(int port) {
        var sender = new JavaMailSenderImpl();
        sender.setHost("127.0.0.1"); sender.setPort(port); sender.setDefaultEncoding("UTF-8");
        sender.getJavaMailProperties().put("mail.smtp.connectiontimeout","2000");
        sender.getJavaMailProperties().put("mail.smtp.timeout","2000");
        sender.getJavaMailProperties().put("mail.smtp.writetimeout","2000");
        return sender;
    }

    @Test
    void actualSmtpReceivesChineseSubjectBodyAndServerSideRecipient() throws Exception {
        try (var smtp = new LocalSmtpServer(false)) {
            var result = service(sender(smtp.port()),"sender@example.com").send(101);
            assertThat(result.status()).isEqualTo("SENT");
            assertThat(result.attemptCount()).isEqualTo(1);
            var message = new MimeMessage(Session.getInstance(new Properties()),
                    new ByteArrayInputStream(smtp.message().getBytes(StandardCharsets.US_ASCII)));
            assertThat(message.getSubject()).isEqualTo("JoyLink 发货通知");
            assertThat(message.getContent().toString()).contains("TEST-101","测试物流","DEMO-101");
            assertThat(smtp.recipient).contains("customer@example.com");
        }
    }

    @Test
    void rejectedSmtpIsPersistedThenExplicitRetrySucceeds() throws Exception {
        try (var rejected = new LocalSmtpServer(true)) {
            var result = service(sender(rejected.port()),"sender@example.com").send(101);
            assertThat(result.status()).isEqualTo("FAILED");
            assertThat(result.lastError()).isEqualTo("SMTP_SEND_FAILED");
            assertThat(result.sentAt()).isNull();
        }
        try (var accepted = new LocalSmtpServer(false)) {
            var result = service(sender(accepted.port()),"sender@example.com").send(101);
            assertThat(result.status()).isEqualTo("SENT");
            assertThat(result.attemptCount()).isEqualTo(2);
            assertThat(result.lastError()).isNull();
        }
    }

    @Test
    void missingConfigurationStaysPendingWithoutAttempt() {
        var result = service(null,"").send(101);
        assertThat(result.configured()).isFalse();
        assertThat(result.status()).isEqualTo("PENDING");
        assertThat(result.attemptCount()).isZero();
        verify(mapper,never()).recordAttempt(anyLong(),anyString(),any());
    }

    @Test
    void successfulRecordDoesNotSendAgain() {
        saved.set(new ShipmentEmail(1,101,"customer@example.com","subject","SENT",1,null,
                LocalDateTime.now(),"TEST","Demo","101"));
        var sender = mock(JavaMailSender.class);
        assertThat(service(sender,"sender@example.com").send(101).status()).isEqualTo("SENT");
        verifyNoInteractions(sender);
        verify(mapper,never()).recordAttempt(anyLong(),anyString(),any());
    }

    @Test
    void malformedSenderDoesNotAttemptSmtp() {
        var sender = mock(JavaMailSender.class);
        assertThat(service(sender,"bad\r\nsender@example.com").send(101).configured()).isFalse();
        verifyNoInteractions(sender);
    }
}
