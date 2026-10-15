package com.joylink.catalog.service;

import com.joylink.catalog.dto.ReservedGame;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public interface InventoryService {
    /** 调用方必须已有建单事务；分类归属竞争时回滚整笔事务后重试。 */
    List<ReservedGame> reserve(@NotEmpty List<@NotNull @Positive Long> gameIds);

    /** 调用方必须已锁订单并确认首次取消/完成；本方法不判断订单幂等。 */
    void release(@NotEmpty List<@NotNull @Positive Long> gameIds);
}
