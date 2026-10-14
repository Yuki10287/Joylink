package com.joylink.notification;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.joylink.notification.mapper.ShipmentEmailMapper;
import com.joylink.notification.model.*;
import com.joylink.notification.model.EmailError;
import com.joylink.notification.model.EmailStatus;
import com.joylink.notification.model.ShipmentEmail;
import com.joylink.notification.service.ShipmentEmailService;
import com.joylink.notification.service.impl.ShipmentEmailServiceImpl;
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
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

class ShipmentEmailServiceTest {
    TestTransactions transactions = new TestTransactions();
    ShipmentEmailMapper mapper = mock(ShipmentEmailMapper.class);
    AtomicReference<ShipmentEmail> saved = new AtomicReference<>(new ShipmentEmail(1,101,"customer@example.com",
            "JoyLink 发货通知", EmailStatus.PENDING,0,null,null));

    ShipmentEmailService service(JavaMailSender sender, String from) {
        var factory = new DefaultListableBeanFactory();
        if (sender != null) factory.registerSingleton("sender",sender);
        when(mapper.find(101)).thenAnswer(x -> saved.get());
        when(mapper.recordAttempt(eq(1L),any(EmailStatus.class),nullable(EmailError.class),anyInt())).thenAnswer(x -> {
            var old = saved.get();
            if (old.attemptCount() != (int) x.getArgument(3)) return 0;
            EmailStatus status = x.getArgument(1);
            saved.set(new ShipmentEmail(1,101,old.recipient(),old.subject(),status,old.attemptCount()+1,
                    x.getArgument(2), status.equals(EmailStatus.SENT) ? LocalDateTime.now() : null));
            return 1;
        });
        return new ShipmentEmailServiceImpl(mapper, factory.getBeanProvider(JavaMailSender.class),from, transactions);
    }

    static class TestTransactions extends AbstractPlatformTransactionManager {
        int commits;
        int failAfterCommit = -1;
        protected Object doGetTransaction() { return new Object(); }
        protected void doBegin(Object transaction, TransactionDefinition definition) {}
        protected void doCommit(DefaultTransactionStatus status) {
            if (++commits == failAfterCommit)
                throw new org.springframework.transaction.TransactionSystemException("Commit response lost");
        }
        protected void doRollback(DefaultTransactionStatus status) {}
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
            var result = service(sender(smtp.port()),"sender@example.com").send(101, new ShipmentDetails("TEST-101", "测试物流", "DEMO-101"));
            assertThat(result.status()).isEqualTo(EmailStatus.SENT);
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
            var result = service(sender(rejected.port()),"sender@example.com").send(101, new ShipmentDetails("TEST-101", "测试物流", "DEMO-101"));
            assertThat(result.status()).isEqualTo(EmailStatus.FAILED);
            assertThat(result.lastError()).isEqualTo(EmailError.SMTP_SEND_FAILED);
            assertThat(result.sentAt()).isNull();
        }
        try (var accepted = new LocalSmtpServer(false)) {
            var result = service(sender(accepted.port()),"sender@example.com").send(101, new ShipmentDetails("TEST-101", "测试物流", "DEMO-101"));
            assertThat(result.status()).isEqualTo(EmailStatus.SENT);
            assertThat(result.attemptCount()).isEqualTo(2);
            assertThat(result.lastError()).isNull();
        }
    }

    @Test
    void missingConfigurationStaysPendingWithoutAttempt() {
        var result = service(null,"").send(101, new ShipmentDetails("TEST-101", "测试物流", "DEMO-101"));
        assertThat(result.configured()).isFalse();
        assertThat(result.status()).isEqualTo(EmailStatus.PENDING);
        assertThat(result.attemptCount()).isZero();
        verify(mapper,never()).recordAttempt(anyLong(),any(EmailStatus.class),any(),anyInt());
    }

    @Test
    void successfulRecordDoesNotSendAgain() {
        saved.set(new ShipmentEmail(1,101,"customer@example.com","subject",EmailStatus.SENT,1,null,
                LocalDateTime.now()));
        var sender = mock(JavaMailSender.class);
        assertThat(service(sender,"sender@example.com").send(101, new ShipmentDetails("TEST-101", "测试物流", "DEMO-101")).status()).isEqualTo(EmailStatus.SENT);
        verifyNoInteractions(sender);
        verify(mapper,never()).recordAttempt(anyLong(),any(EmailStatus.class),any(),anyInt());
    }

    @Test
    void malformedSenderDoesNotAttemptSmtp() {
        var sender = mock(JavaMailSender.class);
        assertThat(service(sender,"bad\r\nsender@example.com").send(101, new ShipmentDetails("TEST-101", "测试物流", "DEMO-101")).configured()).isFalse();
        verifyNoInteractions(sender);
    }

    @Test
    void failedOutcomeWithLostCommitResponseIsNotCountedTwiceOnRetry() {
        var sender = mock(JavaMailSender.class);
        doThrow(new org.springframework.mail.MailSendException("rejected")).doNothing()
                .when(sender).send(any(org.springframework.mail.SimpleMailMessage.class));
        var service = service(sender, "sender@example.com");
        transactions.failAfterCommit = 2;
        var details = new ShipmentDetails("TEST-101", "Demo", "101");
        assertThatThrownBy(() -> service.send(101, details))
                .isInstanceOf(org.springframework.transaction.TransactionSystemException.class);
        assertThat(saved.get().attemptCount()).isEqualTo(1);
        assertThat(saved.get().status()).isEqualTo(EmailStatus.FAILED);
        assertThat(service.send(101, details).attemptCount()).isEqualTo(2);
        verify(sender, times(2)).send(any(org.springframework.mail.SimpleMailMessage.class));
        verify(mapper, times(2)).recordAttempt(anyLong(), any(), any(), anyInt());
    }

    @Test
    void successfulOutcomeWithLostCommitResponseDoesNotSendTwice() {
        var sender = mock(JavaMailSender.class);
        var service = service(sender, "sender@example.com");
        transactions.failAfterCommit = 2;
        var details = new ShipmentDetails("TEST-101", "Demo", "101");
        assertThatThrownBy(() -> service.send(101, details))
                .isInstanceOf(org.springframework.transaction.TransactionSystemException.class);
        assertThat(service.send(101, details).status()).isEqualTo(EmailStatus.SENT);
        assertThat(saved.get().attemptCount()).isEqualTo(1);
        verify(sender).send(any(org.springframework.mail.SimpleMailMessage.class));
        verify(mapper).recordAttempt(anyLong(), any(), any(), anyInt());
    }

    @Test
    void smtpRunsWithoutAnActiveDatabaseTransaction() {
        var sender = mock(JavaMailSender.class);
        doAnswer(invocation -> {
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager
                    .isActualTransactionActive()).isFalse();
            return null;
        }).when(sender).send(any(org.springframework.mail.SimpleMailMessage.class));
        assertThat(service(sender, "sender@example.com")
                .send(101, new ShipmentDetails("TEST", "Demo", "101")).status()).isEqualTo(EmailStatus.SENT);
    }
}
