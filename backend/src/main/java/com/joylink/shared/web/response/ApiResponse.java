package com.joylink.shared.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Objects;
import lombok.Getter;

@Schema(requiredProperties = {"code", "message", "data", "requestId"})
@Getter
@JsonInclude(JsonInclude.Include.ALWAYS)
public final class ApiResponse<T> {
    @Schema(allowableValues = "SUCCESS")
    private final String code = "SUCCESS";
    private final String message = "请求成功";
    @Schema(description = "业务数据；字段始终存在。")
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
