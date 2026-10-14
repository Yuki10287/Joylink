package com.joylink.order.mapper.model;

import com.joylink.catalog.model.ShelfStatus;
import java.math.BigDecimal;

/** 下单时从租赁车重查的游戏当前状态与价格。 */
public class OrderCreationItemRow {

    private Long itemId;
    private Long gameId;
    private String gameName;
    private BigDecimal dailyRent;
    private BigDecimal deposit;
    private ShelfStatus shelfStatus;
    private java.time.LocalDateTime deletedAt;
    private Boolean categoryEnabled;

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public Long getGameId() { return gameId; }
    public void setGameId(Long gameId) { this.gameId = gameId; }
    public String getGameName() { return gameName; }
    public void setGameName(String gameName) { this.gameName = gameName; }
    public BigDecimal getDailyRent() { return dailyRent; }
    public void setDailyRent(BigDecimal dailyRent) { this.dailyRent = dailyRent; }
    public BigDecimal getDeposit() { return deposit; }
    public void setDeposit(BigDecimal deposit) { this.deposit = deposit; }
    public ShelfStatus getShelfStatus() { return shelfStatus; }
    public void setShelfStatus(ShelfStatus shelfStatus) { this.shelfStatus = shelfStatus; }
    public java.time.LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(java.time.LocalDateTime deletedAt) { this.deletedAt = deletedAt; }
    public Boolean getCategoryEnabled() { return categoryEnabled; }
    public void setCategoryEnabled(Boolean categoryEnabled) { this.categoryEnabled = categoryEnabled; }
}
