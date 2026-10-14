package com.joylink.shared.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Objects;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record ValidationError(String field, String message) {
    public ValidationError {
        Objects.requireNonNull(message);
    }
}
