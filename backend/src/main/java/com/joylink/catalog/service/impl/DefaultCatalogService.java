package com.joylink.catalog.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joylink.account.service.AccountService;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.joylink.catalog.CategoryChangedException;
import com.joylink.catalog.CoverStorage;
import com.joylink.catalog.dto.CategoryRequest;
import com.joylink.catalog.dto.CategoryView;
import com.joylink.catalog.dto.CreateGameRequest;
import com.joylink.catalog.dto.GameQuery;
import com.joylink.catalog.dto.GameRequest;
import com.joylink.catalog.dto.GameView;
import com.joylink.catalog.dto.RentalGameView;
import com.joylink.catalog.dto.StockRequest;
import com.joylink.catalog.entity.Category;
import com.joylink.catalog.entity.Game;
import com.joylink.catalog.mapper.CategoryMapper;
import com.joylink.catalog.mapper.GameMapper;
import com.joylink.catalog.service.CatalogService;
import com.joylink.shared.audit.OperationLogEntry;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.response.PageResult;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class DefaultCatalogService implements CatalogService {
    private final CategoryMapper categories;
    private final GameMapper games;
    private final CoverStorage covers;
    private final OperationLogService logs;
    private final PlatformTransactionManager transactionManager;
    private final AccountService accounts;

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional
    public void recordGameVisit(long customerId, long authVersion, long gameId) {
        accounts.checkSessionForOperation(customerId, authVersion);
        var game = getGame(gameId, true);
        var detail = JsonNodeFactory.instance.objectNode()
                .put("gameName", game.name()).put("coverUrl", game.coverUrl());
        logs.append(new OperationLogEntry(ActorKind.CUSTOMER, customerId, OperationSource.REQUEST,
                OperationAction.GAME_VIEWED, EntityType.GAME, gameId, OperationResult.SUCCESS,
                detail, LocalDateTime.now()));
    }

    @Override
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<RentalGameView> getRentalGames(List<Long> gameIds) {
        return gameIds.isEmpty() ? List.of() : games.selectRentalGames(gameIds);
    }

    @Override
    @PreAuthorize("#publicOnly or hasRole('ADMIN')")
    public List<CategoryView> listCategories(boolean publicOnly) {
        return categories.selectList(Wrappers.<Category>lambdaQuery()
                .eq(publicOnly, Category::getEnabled, true).orderByAsc(Category::getId))
                .stream().map(CategoryView::from).toList();
    }

    @Override
    @PreAuthorize("#publicOnly or hasRole('ADMIN')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<GameView> listGames(GameQuery query, boolean publicOnly) {
        var page = games.selectCatalogPage(new Page<>(query.getPage(), query.getPageSize()), query, publicOnly);
        return PageResult.from(page, row -> GameView.from(row.game(), row.categoryName()));
    }

    @Override
    @PreAuthorize("#publicOnly or hasRole('ADMIN')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public GameView getGame(long id, boolean publicOnly) {
        var game = requireGame(id);
        var category = categories.selectById(game.getCategoryId());
        if (publicOnly && (!game.getPublished() || !category.getEnabled())) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        return GameView.from(game, category.getName());
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public CategoryView createCategory(long actorId, CategoryRequest request) {
        var category = new Category();
        category.setName(request.name());
        category.setEnabled(request.enabled());
        categories.insert(category);
        log(actorId, OperationAction.CATEGORY_CREATED, EntityType.CATEGORY, category.getId(), categoryDetail(category));
        return CategoryView.from(category);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public CategoryView updateCategory(long actorId, long id, CategoryRequest request) {
        var category = requireCategory(categories.selectByIdForUpdate(id));
        category.setName(request.name());
        category.setEnabled(request.enabled());
        categories.updateById(category);
        log(actorId, OperationAction.CATEGORY_UPDATED, EntityType.CATEGORY, id, categoryDetail(category));
        return CategoryView.from(category);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void deleteCategory(long actorId, long id) {
        var category = requireCategory(categories.selectByIdForUpdate(id));
        if (games.exists(Wrappers.<Game>lambdaQuery().eq(Game::getCategoryId, id))) {
            throw new BusinessException(ErrorCode.CATEGORY_NOT_EMPTY);
        }
        categories.deleteById(id);
        log(actorId, OperationAction.CATEGORY_DELETED, EntityType.CATEGORY, id, categoryDetail(category));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public GameView createGame(long actorId, CreateGameRequest request) {
        var category = requireCategory(categories.selectByIdForShare(request.getCategoryId()));
        var game = new Game();
        copyDetails(game, request);
        game.setTotalStock(request.getTotalStock());
        game.setOccupiedStock(0);
        games.insert(game);
        log(actorId, OperationAction.GAME_CREATED, EntityType.GAME, game.getId(),
                gameDetail(game).put("totalStock", game.getTotalStock()));
        return GameView.from(game, category.getName());
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(propagation = Propagation.NEVER)
    public GameView updateGame(long actorId, long id, GameRequest request) {
        var transaction = new TransactionTemplate(transactionManager);
        for (int attempt = 0; ; attempt++) {
            try {
                return transaction.execute(status -> updateGameInTransaction(actorId, id, request));
            } catch (CategoryChangedException exception) {
                // 分类锁集合已失效；上一事务已回滚，再重新读取分类并按编号加锁。
                if (attempt == 2) throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "游戏分类正在变更，请稍后重试");
            }
        }
    }

    private GameView updateGameInTransaction(long actorId, long id, GameRequest request) {
        long observedCategory = requireGame(id).getCategoryId();
        for (long categoryId : Stream.of(observedCategory, request.getCategoryId()).distinct().sorted().toList()) {
            var category = categories.selectByIdForShare(categoryId);
            if (category == null) {
                if (categoryId == request.getCategoryId()) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
                throw new CategoryChangedException();
            }
        }
        var game = games.selectOne(Wrappers.<Game>lambdaQuery().eq(Game::getId, id).last("FOR UPDATE"));
        if (game.getCategoryId() != observedCategory) throw new CategoryChangedException();
        copyDetails(game, request);
        games.updateById(game);
        log(actorId, OperationAction.GAME_UPDATED, EntityType.GAME, id, gameDetail(game));
        return GameView.from(game, categories.selectById(game.getCategoryId()).getName());
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public GameView changeStock(long actorId, long id, StockRequest request) {
        if (games.update(Wrappers.<Game>lambdaUpdate()
                .eq(Game::getId, id).le(Game::getOccupiedStock, request.totalStock())
                .set(Game::getTotalStock, request.totalStock())) != 1) {
            requireGame(id);
            throw new BusinessException(ErrorCode.STOCK_BELOW_OCCUPIED);
        }
        // 条件更新已持有行锁，日志读取同一次成功调整后的占用量。
        var game = games.selectById(id);
        log(actorId, OperationAction.GAME_STOCK_CHANGED, EntityType.GAME, id,
                JsonNodeFactory.instance.objectNode().put("totalStock", game.getTotalStock())
                        .put("occupiedStock", game.getOccupiedStock()));
        return GameView.from(game, categories.selectById(game.getCategoryId()).getName());
    }

    private Game requireGame(long id) {
        var game = games.selectById(id);
        if (game == null) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return game;
    }

    private Category requireCategory(Category category) {
        if (category == null) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return category;
    }

    private void copyDetails(Game game, GameRequest request) {
        game.setCategoryId(request.getCategoryId());
        game.setName(request.getName());
        covers.requireExisting(request.getCoverUrl());
        game.setCoverUrl(request.getCoverUrl());
        game.setDescription(request.getDescription().strip());
        game.setLanguages(List.copyOf(request.getLanguages()));
        game.setMinPlayers(request.getMinPlayers());
        game.setMaxPlayers(request.getMaxPlayers());
        game.setDailyRent(request.getDailyRent());
        game.setDeposit(request.getDeposit());
        game.setPublished(request.getPublished());
    }

    private ObjectNode categoryDetail(Category category) {
        return JsonNodeFactory.instance.objectNode().put("name", category.getName()).put("enabled", category.getEnabled());
    }

    private ObjectNode gameDetail(Game game) {
        return JsonNodeFactory.instance.objectNode().put("categoryId", game.getCategoryId().toString())
                .put("name", game.getName()).put("published", game.getPublished())
                .put("dailyRent", game.getDailyRent().toPlainString()).put("deposit", game.getDeposit().toPlainString());
    }

    private void log(long actorId, OperationAction action, EntityType type, long id, ObjectNode detail) {
        logs.append(new OperationLogEntry(ActorKind.ADMIN, actorId, OperationSource.REQUEST, action,
                type, id, OperationResult.SUCCESS, detail, LocalDateTime.now()));
    }
}
