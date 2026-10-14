package com.joylink.shared.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Timeout(15)
class SchedulingConfigurationTests {
    @Test
    void blockedMailDoesNotBlockOrderTasksAndMailRemainsSerial() throws Exception {
        try (var context = new AnnotationConfigApplicationContext(SchedulingConfiguration.class)) {
            var mail = context.getBean("mailTaskScheduler", ThreadPoolTaskScheduler.class);
            var order = context.getBean("taskScheduler", ThreadPoolTaskScheduler.class);
            var started = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var concurrent = new AtomicInteger();
            var maximum = new AtomicInteger();
            Runnable sending = () -> {
                maximum.accumulateAndGet(concurrent.incrementAndGet(), Math::max);
                started.countDown();
                try {
                    assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(exception);
                } finally {
                    concurrent.decrementAndGet();
                }
            };
            var first = mail.schedule(sending, Instant.now());
            try {
                assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
                var second = mail.schedule(sending, Instant.now());
                var orderDone = new CountDownLatch(1);
                order.schedule(orderDone::countDown, Instant.now());
                assertThat(orderDone.await(2, TimeUnit.SECONDS)).isTrue();
                release.countDown();
                first.get(2, TimeUnit.SECONDS);
                second.get(2, TimeUnit.SECONDS);
                assertThat(maximum).hasValue(1);
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void contextShutdownRejectsNewWorkAndLetsActiveMailFinish() throws Exception {
        var context = new AnnotationConfigApplicationContext(SchedulingConfiguration.class);
        var mail = context.getBean("mailTaskScheduler", ThreadPoolTaskScheduler.class);
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var interrupted = new AtomicBoolean();
        var closingThread = Executors.newSingleThreadExecutor();
        try {
            var sending = mail.schedule(() -> {
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException exception) {
                    interrupted.set(true);
                    Thread.currentThread().interrupt();
                }
            }, Instant.now());
            assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
            var closing = closingThread.submit(context::close);
            await().atMost(Duration.ofSeconds(2)).until(() -> mail.getScheduledExecutor().isShutdown());
            assertThat(closing).isNotDone();
            assertThatThrownBy(() -> mail.schedule(() -> {}, Instant.now()))
                    .isInstanceOf(RejectedExecutionException.class);
            release.countDown();
            sending.get(2, TimeUnit.SECONDS);
            closing.get(2, TimeUnit.SECONDS);
            assertThat(interrupted).isFalse();
        } finally {
            release.countDown();
            context.close();
            closingThread.shutdownNow();
        }
    }
}
