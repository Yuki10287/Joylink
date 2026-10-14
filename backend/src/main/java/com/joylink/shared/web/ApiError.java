package com.joylink.shared.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.joylink.shared.error.ErrorCode;

/** Shared error shape; requestNo is retained for payment retries. */
public record ApiError(ErrorCode code, String message,
        @JsonInclude(JsonInclude.Include.NON_NULL) String requestNo) {
    public ApiError(ErrorCode code, String message) { this(code, message, null); }
}
