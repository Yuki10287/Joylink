package com.joylink.order.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TrackingRequest(
        @NotBlank(message = "请填写物流单号") @Size(max = 255, message = "物流单号最多 255 个字符") String tracking) {
    public TrackingRequest {
        if (tracking != null) tracking = tracking.strip();
    }

    // 履约接口只接受整单单号，拒绝附带游戏子集等未约定字段。
    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("请求包含未支持的字段");
    }
}
