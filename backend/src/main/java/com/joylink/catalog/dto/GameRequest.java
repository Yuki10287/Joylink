package com.joylink.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.validator.constraints.UniqueElements;

@Getter
@Setter
public class GameRequest {
    @NotNull(message = "请选择分类")
    @Positive(message = "分类编号必须为正整数")
    @Schema(type = "string", pattern = "^[0-9]+$")
    private Long categoryId;

    @NotBlank(message = "游戏名称不能为空")
    private String name;

    @NotBlank(message = "请上传游戏封面")
    @Size(max = 2048, message = "封面地址最多 2048 个字符")
    @Pattern(regexp = "/media/covers/[a-zA-Z0-9-]+\\.(png|jpg)", message = "请选择已上传的游戏封面")
    @Schema(description = "必填；上传接口返回的公开资源路径。服务端校验文件存在，不接受外链。")
    private String coverUrl;

    @NotBlank(message = "请填写游戏简介")
    @Size(min = 1, max = 2000, message = "游戏简介长度须为 1～2000 个字符")
    @Schema(description = "必填，1～2000 个字符，不能全部为空白。")
    private String description;

    @NotEmpty(message = "至少填写一种语言")
    @UniqueElements(message = "语言不能重复")
    private List<@NotBlank(message = "语言不能为空") String> languages;

    @NotEmpty(message = "至少填写一种游玩人数")
    @UniqueElements(message = "游玩人数不能重复")
    private List<@NotNull(message = "游玩人数不能为空") @Positive(message = "游玩人数必须为正整数") Integer> playerCounts;

    @NotNull(message = "请填写日租金")
    @DecimalMin(value = "0", message = "日租金不能为负数")
    @Digits(integer = 10, fraction = 2, message = "日租金最多十位整数和两位小数")
    private BigDecimal dailyRent;

    @NotNull(message = "请填写押金")
    @DecimalMin(value = "0", message = "押金不能为负数")
    @Digits(integer = 10, fraction = 2, message = "押金最多十位整数和两位小数")
    private BigDecimal deposit;

    @NotNull(message = "请选择游戏是否上架")
    private Boolean published;
}
