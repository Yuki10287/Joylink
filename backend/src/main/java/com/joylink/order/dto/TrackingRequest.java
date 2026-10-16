package com.joylink.order.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(type = "object", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record TrackingRequest(
        @NotBlank(message = "请填写物流单号") @Size(min = 1, max = 255, message = "物流单号长度须为 1～255 个字符") String tracking) {
    public TrackingRequest {
        if (tracking != null) tracking = tracking.strip();
    }

    // 履约接口只接受整单单号，拒绝附带游戏子集等未约定字段。
    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("请求包含未支持的字段");
    }
}
