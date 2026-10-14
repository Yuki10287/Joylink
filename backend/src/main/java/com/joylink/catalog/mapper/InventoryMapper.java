package com.joylink.catalog.mapper;

import com.joylink.catalog.model.InventoryStock;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface InventoryMapper {
    List<InventoryStock> findInventoryForUpdate(@Param("gameIds") List<Long> gameIds);
    int decrementInventory(@Param("gameId") long gameId);
}
