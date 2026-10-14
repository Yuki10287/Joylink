package com.joylink.shared.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.joylink.shared.error.ErrorCode;
import java.util.List;
import java.util.Objects;
import lombok.Getter;

@Getter
@JsonInclude(JsonInclude.Include.ALWAYS)
public final class ErrorResponse {
    private final ErrorCode code;
    private final String message;
    private final Object data = null;
    private final List<ValidationError> errors;
    private final String requestId;

    public ErrorResponse(ErrorCode code, String message, List<ValidationError> errors, String requestId) {
        this.code = Objects.requireNonNull(code);
        this.message = Objects.requireNonNull(message);
        this.requestId = Objects.requireNonNull(requestId);
        this.errors = List.copyOf(errors);
        if ((code == ErrorCode.VALIDATION_FAILED) == errors.isEmpty()) {
            throw new IllegalArgumentException("Only validation failures must contain validation details");
        }
    }

    public static ErrorResponse of(ErrorCode code, String requestId) {
        return of(code, null, List.of(), requestId);
    }

    public static ErrorResponse of(ErrorCode code, String publicMessage, List<ValidationError> details, String requestId) {
        return new ErrorResponse(code, publicMessage == null ? code.getDefaultMessage() : publicMessage, details, requestId);
    }
}
