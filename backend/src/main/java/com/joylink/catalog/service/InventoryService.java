package com.joylink.catalog.service;

import java.util.List;

public interface InventoryService {
    /** Locks sorted inventory rows and deducts all games, or returns false without deduction. */
    boolean occupyForPayment(List<Long> gameIds);
}
