package com.joylink.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.joylink.order.entity.RentalCart;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RentalCartMapper extends BaseMapper<RentalCart> {
    // 原子初始化并取得租赁车行锁，串行化同一顾客的修改，不覆盖已选租期。
    @Insert("""
            INSERT INTO rental_cart (customer_id) VALUES (#{customerId})
            ON DUPLICATE KEY UPDATE customer_id = #{customerId}
            """)
    int createOrLock(@Param("customerId") long customerId);
}
