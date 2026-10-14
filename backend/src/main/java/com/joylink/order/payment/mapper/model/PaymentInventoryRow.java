package com.joylink.order.payment.mapper.model;

/** 支付时按游戏 ID 排序加锁的库存行。 */
public class PaymentInventoryRow {

    private Long gameId;
    private Integer availableQuantity;
    private Integer version;

    public Long getGameId() { return gameId; }
    public void setGameId(Long gameId) { this.gameId = gameId; }
    public Integer getAvailableQuantity() { return availableQuantity; }
    public void setAvailableQuantity(Integer availableQuantity) { this.availableQuantity = availableQuantity; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
}
