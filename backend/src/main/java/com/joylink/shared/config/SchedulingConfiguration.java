package com.joylink.shared.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class SchedulingConfiguration {
    @Bean
    Clock clock() {
        // 供调用时间记录使用；订单期限的判定时间仍须在取得锁后读取数据库。
        return Clock.systemUTC();
    }

    @Bean
    ThreadPoolTaskScheduler taskScheduler(Clock clock) {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("joylink-order-");
        scheduler.setPoolSize(2);
        scheduler.setClock(clock);
        scheduler.setRemoveOnCancelPolicy(true);
        scheduler.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
        scheduler.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        // 使用 Spring 的协调停机：关闭时拒绝新任务，先等待正在执行的任务结束。
        // 不启用 waitForTasksToCompleteOnShutdown，避免推迟拒绝新任务的时点。
        scheduler.setAwaitTerminationSeconds(20);
        return scheduler;
    }
}
