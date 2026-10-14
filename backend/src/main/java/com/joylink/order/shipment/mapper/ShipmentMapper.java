package com.joylink.order.shipment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.model.RentalOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ShipmentMapper extends BaseMapper<RentalOrder> {
    default Page<RentalOrder> list(OrderStatus status, int page, int size) {
        return selectPage(new Page<RentalOrder>(page, size),
                Wrappers.<RentalOrder>lambdaQuery().eq(status != null, RentalOrder::getStatus, status)
                        .orderByDesc(RentalOrder::getCreatedAt, RentalOrder::getId));
    }
    RentalOrder lock(@Param("orderId") long orderId);
    int ship(@Param("orderId") long orderId, @Param("carrier") String carrier,
            @Param("trackingNo") String trackingNo);
    int insertHistory(@Param("orderId") long orderId, @Param("adminId") long adminId);
}
