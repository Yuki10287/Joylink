package com.joylink.order.shipment.mapper;

import java.util.List;
import com.joylink.order.model.RentalOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ShipmentMapper {
    List<RentalOrder> list(@Param("status") String status, @Param("offset") long offset,
            @Param("size") int size);
    long count(@Param("status") String status);
    RentalOrder find(@Param("orderId") long orderId);
    RentalOrder lock(@Param("orderId") long orderId);
    int ship(@Param("orderId") long orderId, @Param("carrier") String carrier,
            @Param("trackingNo") String trackingNo);
    int insertHistory(@Param("orderId") long orderId, @Param("adminId") long adminId);
    int insertAudit(@Param("orderId") long orderId, @Param("adminId") long adminId,
            @Param("carrier") String carrier, @Param("trackingNo") String trackingNo);
    int queueEmail(@Param("orderId") long orderId);
}
