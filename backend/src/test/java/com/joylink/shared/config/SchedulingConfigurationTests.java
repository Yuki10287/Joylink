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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Timeout(15)
class SchedulingConfigurationTests {
    @Test
    void contextShutdownRejectsNewWorkAndLetsActiveOrderTaskFinish() throws Exception {
        var context = new AnnotationConfigApplicationContext(SchedulingConfiguration.class);
        var scheduler = context.getBean("taskScheduler", ThreadPoolTaskScheduler.class);
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var interrupted = new AtomicBoolean();
        var closingThread = Executors.newSingleThreadExecutor();
        try {
            var running = scheduler.schedule(() -> {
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
            await().atMost(Duration.ofSeconds(2)).until(() -> scheduler.getScheduledExecutor().isShutdown());
            assertThat(closing).isNotDone();
            assertThatThrownBy(() -> scheduler.schedule(() -> {}, Instant.now()))
                    .isInstanceOf(RejectedExecutionException.class);
            release.countDown();
            running.get(2, TimeUnit.SECONDS);
            closing.get(2, TimeUnit.SECONDS);
            assertThat(interrupted).isFalse();
        } finally {
            release.countDown();
            context.close();
            closingThread.shutdownNow();
        }
    }
}
