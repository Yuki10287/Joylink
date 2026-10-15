package com.joylink.catalog.dto;

import com.joylink.catalog.entity.Game;
import java.math.BigDecimal;

/** 占用成功后、游戏行锁保护下取得的建单快照。 */
public record ReservedGame(long id, String name, BigDecimal dailyRent, BigDecimal deposit) {
    public static ReservedGame from(Game game) {
        return new ReservedGame(game.getId(), game.getName(), game.getDailyRent(), game.getDeposit());
    }
}
