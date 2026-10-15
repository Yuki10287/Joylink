package com.joylink.order;

import com.joylink.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderDeadlineTask {
    private final OrderService orders;

    @Scheduled(cron = "${joylink.order.expiry-cron:*/10 * * * * *}", scheduler = "taskScheduler")
    public void cancelExpiredOrders() {
        orders.cancelExpiredOrders();
    }

    @Scheduled(cron = "${joylink.order.receipt-cron:*/10 * * * * *}", scheduler = "taskScheduler")
    public void receiveDueOrders() {
        orders.receiveDueOrders();
    }
}
