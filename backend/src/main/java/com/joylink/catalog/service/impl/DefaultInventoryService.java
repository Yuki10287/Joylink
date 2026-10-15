package com.joylink.catalog.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.catalog.CategoryChangedException;
import com.joylink.catalog.dto.ReservedGame;
import com.joylink.catalog.entity.Game;
import com.joylink.catalog.mapper.CategoryMapper;
import com.joylink.catalog.mapper.GameMapper;
import com.joylink.catalog.service.InventoryService;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class DefaultInventoryService implements InventoryService {
    private final GameMapper games;
    private final CategoryMapper categories;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<ReservedGame> reserve(List<Long> gameIds) {
        var ids = orderedUniqueIds(gameIds);
        Map<Long, Game> observed = games.selectByIds(ids).stream()
                .collect(Collectors.toMap(Game::getId, Function.identity()));
        for (long id : ids) {
            if (!observed.containsKey(id)) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        var categoryIds = observed.values().stream().map(Game::getCategoryId).distinct().sorted().toList();
        for (long categoryId : categoryIds) {
            var category = categories.selectByIdForShare(categoryId);
            if (category == null) {
                throw new CategoryChangedException();
            }
            if (!category.getEnabled()) {
                var game = observed.values().stream().filter(value -> value.getCategoryId() == categoryId)
                        .findFirst().orElseThrow();
                throw unavailable(game);
            }
        }
        for (long id : ids) {
            var game = observed.get(id);
            if (games.reserve(id, game.getCategoryId()) != 1) {
                var current = games.selectById(id);
                if (!current.getCategoryId().equals(game.getCategoryId())) {
                    throw new CategoryChangedException();
                }
                if (!current.getPublished()) throw unavailable(current);
                throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK, "游戏“" + current.getName() + "”可租库存不足");
            }
        }
        // 条件 UPDATE 已持有全部游戏行锁；此时读取的名称和价格可供订单保存快照。
        return games.selectList(Wrappers.<Game>lambdaQuery().in(Game::getId, ids).orderByAsc(Game::getId))
                .stream().map(ReservedGame::from).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(List<Long> gameIds) {
        for (long id : orderedUniqueIds(gameIds)) {
            if (games.update(Wrappers.<Game>lambdaUpdate()
                    .eq(Game::getId, id).ge(Game::getOccupiedStock, 1)
                    .setDecrBy(Game::getOccupiedStock, 1)) != 1) {
                throw new IllegalStateException("Inventory release requires an existing occupation");
            }
        }
    }

    private List<Long> orderedUniqueIds(List<Long> ids) {
        var ordered = ids.stream().distinct().sorted().toList();
        if (ordered.size() != ids.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "同款游戏不能重复");
        }
        return ordered;
    }

    private BusinessException unavailable(Game game) {
        return new BusinessException(ErrorCode.GAME_NOT_RENTABLE, "游戏“" + game.getName() + "”当前不可租");
    }
}
