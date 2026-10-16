package com.joylink.order.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(type = "object", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record ReturnCompletionRequest() {
    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("确认归还只能处理整单，不接受额外字段");
    }
}
