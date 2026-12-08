package com.joylink.operations;

import org.springframework.util.Assert;

/** 浏览事件的持久化 JSON 结构；读写共用，损坏记录显式报错。 */
public record GameVisitDetail(String gameName, String coverUrl) {
    public GameVisitDetail {
        Assert.hasText(gameName, "浏览记录必须包含游戏名称");
        Assert.notNull(coverUrl, "浏览记录必须包含封面地址");
    }
}
