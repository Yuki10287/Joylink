package com.joylink.order.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;

/** 名称来自下单快照，封面仅用于识别卡带，读取目录中的当前图片。 */
@Schema(requiredProperties = {"gameId", "gameName", "coverUrl"})
public record OrderGamePreview(
        @JsonIgnore @Schema(hidden = true) Long orderId,
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long gameId,
        String gameName,
        String coverUrl) {}
