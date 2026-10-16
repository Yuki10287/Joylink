package com.joylink.order.service.impl;

import com.joylink.order.dto.OrderStatistics;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.enums.PaymentResult;
import com.joylink.order.mapper.OrderStatisticsMapper;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.service.OrderStatisticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DefaultOrderStatisticsService implements OrderStatisticsService {
    private final RentalOrderMapper orders;
    private final OrderStatisticsMapper statistics;

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrderStatistics getStatistics() {
        return new OrderStatistics(orders.selectCount(null),
                statistics.sumRentIncome(PaymentResult.SUCCESS, OrderStatus.CANCELLED),
                statistics.countGameRentals(PaymentResult.SUCCESS, OrderStatus.CANCELLED));
    }
}
