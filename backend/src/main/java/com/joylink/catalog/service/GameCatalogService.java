package com.joylink.catalog.service;

import com.joylink.catalog.dto.GameCatalogItem;
import com.joylink.catalog.dto.GameCatalogPage;
import com.joylink.catalog.model.CatalogQuery;
import java.util.Optional;

/** Public business contract. */
public interface GameCatalogService {
    GameCatalogPage list(CatalogQuery query);
    Optional<GameCatalogItem> findById(long id);
}
