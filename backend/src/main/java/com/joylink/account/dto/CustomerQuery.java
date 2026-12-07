package com.joylink.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerQuery {
    @Size(max = 100, message = "搜索内容最多 100 个字符")
    private String keyword;
    @Min(1) @Max(9_007_199_254_740_991L)
    @Schema(defaultValue = "1")
    private long page = 1;
    @Min(1) @Max(100)
    @Schema(defaultValue = "10")
    private long pageSize = 10;
}
