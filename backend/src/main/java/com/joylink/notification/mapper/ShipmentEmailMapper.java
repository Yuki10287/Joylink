package com.joylink.notification.mapper;

import com.joylink.notification.model.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ShipmentEmailMapper {
    ShipmentEmail find(@Param("orderId") long orderId);
    int recordAttempt(@Param("id") long id, @Param("status") EmailStatus status,
            @Param("error") EmailError error, @Param("previousCount") int previousCount);
    int queue(@Param("orderId") long orderId, @Param("recipient") String recipient, @Param("subject") String subject,
            @Param("type") EmailType type, @Param("status") EmailStatus status);
}
