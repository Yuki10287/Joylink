package com.joylink.order.cart.mapper.model;

/**
 * 可加入租赁车的游戏存在性投影。
 *
 * AI 辅助：状态过滤边界经 Codex 协助整理，并按目录可见性规则复核。
 */
public class RentableGameRow {

    private Long gameId;

    public Long getGameId() {
        return gameId;
    }

    public void setGameId(Long gameId) {
        this.gameId = gameId;
    }
}
