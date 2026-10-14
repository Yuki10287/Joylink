package com.joylink.order.shipment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.model.RentalOrder;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ShipmentMapper extends BaseMapper<RentalOrder> {
    default List<RentalOrder> list(OrderStatus status, long offset, int size) {
        return selectPage(new Page<RentalOrder>(offset / size + 1, size, false),
                Wrappers.<RentalOrder>lambdaQuery().eq(status != null, RentalOrder::getStatus, status)
                        .orderByDesc(RentalOrder::getCreatedAt, RentalOrder::getId)).getRecords();
    }
    default long count(OrderStatus status) {
        return selectCount(Wrappers.<RentalOrder>lambdaQuery().eq(status != null, RentalOrder::getStatus, status));
    }
    default RentalOrder find(long orderId) { return selectById(orderId); }
    RentalOrder lock(@Param("orderId") long orderId);
    int ship(@Param("orderId") long orderId, @Param("carrier") String carrier,
            @Param("trackingNo") String trackingNo);
    int insertHistory(@Param("orderId") long orderId, @Param("adminId") long adminId);
}
