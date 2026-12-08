package com.joylink.catalog.service;

import com.joylink.catalog.dto.CategoryRequest;
import com.joylink.catalog.dto.CategoryView;
import com.joylink.catalog.dto.CreateGameRequest;
import com.joylink.catalog.dto.GameQuery;
import com.joylink.catalog.dto.GameRequest;
import com.joylink.catalog.dto.GameView;
import com.joylink.catalog.dto.RentalGameView;
import com.joylink.catalog.dto.StockRequest;
import com.joylink.shared.web.response.PageResult;
import jakarta.validation.Valid;
import java.util.List;

public interface CatalogService {
    List<CategoryView> listCategories(boolean publicOnly);
    PageResult<GameView> listGames(@Valid GameQuery query, boolean publicOnly);
    GameView getGame(long id, boolean publicOnly);
    /** 由目录媒体存储解析当前封面的缩略图地址，调用方不拼接文件名。 */
    String thumbnailUrl(String coverUrl);
    /** 租赁车保留已下架条目，返回当前可租资格供顾客调整。 */
    List<RentalGameView> getRentalGames(List<Long> gameIds);
    CategoryView createCategory(long actorId, @Valid CategoryRequest request);
    CategoryView updateCategory(long actorId, long id, @Valid CategoryRequest request);
    void deleteCategory(long actorId, long id);
    GameView createGame(long actorId, @Valid CreateGameRequest request);
    GameView updateGame(long actorId, long id, @Valid GameRequest request);
    GameView changeStock(long actorId, long id, @Valid StockRequest request);
}
