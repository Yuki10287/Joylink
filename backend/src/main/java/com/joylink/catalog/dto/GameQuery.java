package com.joylink.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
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
    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    private Long categoryId;
    private String language;
    @Positive(message = "游玩人数必须为正整数")
    private Integer playerCount;
    private Boolean available;
    @Min(value = 1, message = "页码至少为 1")
    @Max(value = 9_007_199_254_740_991L, message = "页码超出允许范围")
    @Schema(defaultValue = "1")
    private long page = 1;
    @Min(value = 1, message = "每页至少一条")
    @Max(value = 100, message = "每页最多一百条")
    @Schema(defaultValue = "20")
    private long pageSize = 20;
}
