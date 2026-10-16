package com.joylink.catalog.dto;

import com.joylink.catalog.CatalogSort;
import com.joylink.catalog.CatalogPlayerRange;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import java.util.List;

@Getter
@Setter
public class GameQuery {
    private String name;
    @NotNull
    @Parameter(array = @ArraySchema(schema = @Schema(type = "string", pattern = "^[1-9][0-9]*$")))
    @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED, description = "可重复传入分类编号，匹配任一分类；省略或空数组表示不限。")
    private List<@NotNull @Positive(message = "分类编号必须为正整数") Long> categoryIds = List.of();
    @NotNull
    @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED, description = "可重复传入语言代码，匹配任一语言；省略或空数组表示不限。")
    private List<@NotBlank(message = "语言不能为空") String> languages = List.of();
    @NotNull
    @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED, description = "按最少和最多同机游玩人数同时匹配任一规格；省略或空数组表示不限。SINGLE=1人，ONE_TO_TWO=1至2人，ONE_TO_FOUR=1至4人，ONE_TO_EIGHT=1至8人，TWO=2人，TWO_TO_EIGHT=2至8人。")
    private List<@NotNull CatalogPlayerRange> playerRanges = List.of();
    private Boolean available;
    @NotNull(message = "排序方式不能为空")
    @Schema(defaultValue = "DEFAULT", requiredMode = Schema.RequiredMode.NOT_REQUIRED,
            description = "默认按游戏编号升序；日租金或押金相同时按编号升序。排序后分页。")
    private CatalogSort sort = CatalogSort.DEFAULT;
    @Min(value = 1, message = "页码至少为 1")
    @Max(value = 9_007_199_254_740_991L, message = "页码超出允许范围")
    @Schema(defaultValue = "1")
    private long page = 1;
    @Min(value = 1, message = "每页至少一条")
    @Max(value = 100, message = "每页最多一百条")
    @Schema(defaultValue = "20")
    private long pageSize = 20;
}
