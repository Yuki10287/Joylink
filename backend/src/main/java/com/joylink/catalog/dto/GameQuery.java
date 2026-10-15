package com.joylink.catalog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class GameQuery {
    private String name;
    @Positive(message = "分类编号必须为正整数")
    private Long categoryId;
    private String language;
    @Positive(message = "游玩人数必须为正整数")
    private Integer playerCount;
    private Boolean available;
    @Min(value = 1, message = "页码至少为 1")
    @Max(value = 9_007_199_254_740_991L, message = "页码超出允许范围")
    private long page = 1;
    @Min(value = 1, message = "每页至少一条")
    @Max(value = 100, message = "每页最多一百条")
    private long pageSize = 20;
}
