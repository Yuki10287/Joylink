package com.joylink.shared.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Objects;

@Schema(requiredProperties = {"field", "message"})
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ValidationError(@Schema(types = {"string", "null"}) String field, String message) {
    public ValidationError {
        Objects.requireNonNull(message);
    }
}
