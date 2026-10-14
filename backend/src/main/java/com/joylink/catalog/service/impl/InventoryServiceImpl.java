package com.joylink.catalog.service.impl;

import com.joylink.catalog.mapper.InventoryMapper;
import com.joylink.catalog.model.InventoryStock;
import com.joylink.catalog.service.InventoryService;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryServiceImpl implements InventoryService {
    private final InventoryMapper mapper;
    public InventoryServiceImpl(InventoryMapper mapper) { this.mapper = mapper; }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean occupyForPayment(List<Long> gameIds) {
        List<Long> ordered = gameIds.stream().distinct().sorted().toList();
        if (ordered.isEmpty()) return false;
        Map<Long, InventoryStock> stocks = mapper.findInventoryForUpdate(ordered).stream()
                .collect(Collectors.toMap(InventoryStock::getGameId, Function.identity()));
        for (long id : ordered) {
            var stock = stocks.get(id);
            if (stock == null || stock.getAvailableQuantity() == null || stock.getAvailableQuantity() <= 0) return false;
        }
        for (long id : ordered) {
            if (mapper.decrementInventory(id) != 1) throw new IllegalStateException("Inventory write count mismatch");
        }
        return true;
    }
}
