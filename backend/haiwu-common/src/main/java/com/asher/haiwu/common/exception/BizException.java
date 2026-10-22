package com.asher.haiwu.common.exception;

import com.asher.haiwu.common.api.ErrorCode;
import lombok.Getter;

/**
 * 业务异常：由全局异常处理器转成统一响应包。
 *
 * <p>{@code data} 是错误响应的附加载荷（如 {@code 1004} 的 {@code retryAfterSeconds}、
 * {@code 2009} 的最新 preview），可空。业务码本身不带 data，需要时用带 data 的构造器。
 */
@Getter
public class BizException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int code;
    private final transient Object data;

    public BizException(ErrorCode errorCode) {
        this(errorCode, errorCode.getMessage(), null);
    }

    public BizException(ErrorCode errorCode, String message) {
        this(errorCode, message, null);
    }

    public BizException(ErrorCode errorCode, String message, Object data) {
        this(errorCode.getCode(), message, data);
    }

    /** 上游透传过来的裸码值（Feign ErrorDecoder 用），不经过枚举。 */
    public BizException(int code, String message, Object data) {
        super(message);
        this.code = code;
        this.data = data;
    }
}