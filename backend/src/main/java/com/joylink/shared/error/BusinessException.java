package com.joylink.shared.error;

import java.util.Objects;
import lombok.Getter;

/** 业务原因与 HTTP 无关；公开提示只能使用受控文案，不能传入底层异常消息。 */
@Getter
public class BusinessException extends RuntimeException {
    private final ErrorCode code;
    private final String publicMessage;

    public BusinessException(ErrorCode code) {
        this(code, null);
    }

    public BusinessException(ErrorCode code, String publicMessage) {
        super(Objects.requireNonNull(code).name());
        this.code = code;
        this.publicMessage = publicMessage;
    }
}
