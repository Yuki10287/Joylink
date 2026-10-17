package com.joylink.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.joylink.order.entity.RentalOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import java.time.LocalDateTime;

@Mapper
public interface RentalOrderMapper extends BaseMapper<RentalOrder> {
    // 期限判定在取得行锁后独立取数据库时间，避免把等待锁之前的时刻当成支付时间。
    @Select("SELECT CURRENT_TIMESTAMP(6)")
    LocalDateTime currentTime();
}
