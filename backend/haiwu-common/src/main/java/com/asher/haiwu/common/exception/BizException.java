package com.asher.haiwu.common.exception;

import com.asher.haiwu.common.api.ErrorCode;
import lombok.Getter;

/**
 * 业务异常：由全局异常处理器转成统一响应包。
 */
@Getter
public class BizException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int code;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }
}
