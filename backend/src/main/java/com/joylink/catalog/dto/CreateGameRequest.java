package com.joylink.catalog.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateGameRequest extends GameRequest {
    @NotNull(message = "请填写总库存")
    @Min(value = 0, message = "总库存不能为负数")
    private Integer totalStock;
}
