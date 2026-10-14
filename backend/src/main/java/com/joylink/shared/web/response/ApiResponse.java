package com.joylink.shared.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Objects;
import lombok.Getter;

@Getter
@JsonInclude(JsonInclude.Include.ALWAYS)
public final class ApiResponse<T> {
    private final String code = "SUCCESS";
    private final String message = "请求成功";
    private final T data;
    private final String requestId;

    public ApiResponse(T data, String requestId) {
        this.data = data;
        this.requestId = Objects.requireNonNull(requestId);
    }

    public static <T> ApiResponse<T> ok(T data, String requestId) {
        return new ApiResponse<>(data, requestId);
    }

    public static ApiResponse<Void> ok(String requestId) {
        return ok(null, requestId);
    }
}
