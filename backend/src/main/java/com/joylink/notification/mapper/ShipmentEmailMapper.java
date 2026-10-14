package com.joylink.notification.mapper;

import com.joylink.notification.model.ShipmentEmail;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ShipmentEmailMapper {
    ShipmentEmail find(@Param("orderId") long orderId);
    ShipmentEmail lock(@Param("orderId") long orderId);
    int recordAttempt(@Param("id") long id, @Param("status") String status,
            @Param("error") String error);
}
