package com.asher.haiwu.common.api;

import java.io.Serializable;
import lombok.Data;

/**
 * 全站统一响应包 {code, message, data, traceId}。
 */
@Data
public class ApiResponse<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private int code;
    private String message;
    private T data;
    private String traceId;

    public static <T> ApiResponse<T> ok(T data) {
        ApiResponse<T> r = new ApiResponse<>();
        r.code = ErrorCode.SUCCESS.getCode();
        r.message = ErrorCode.SUCCESS.getMessage();
        r.data = data;
        return r;
    }

    public static <T> ApiResponse<T> fail(ErrorCode errorCode) {
        return fail(errorCode.getCode(), errorCode.getMessage());
    }

    public static <T> ApiResponse<T> fail(int code, String message) {
        ApiResponse<T> r = new ApiResponse<>();
        r.code = code;
        r.message = message;
        return r;
    }

    public static <T> ApiResponse<T> fail(int code, String message, T data) {
        ApiResponse<T> r = fail(code, message);
        r.data = data;
        return r;
    }

    public static <T> ApiResponse<T> fail(ErrorCode errorCode, T data) {
        return fail(errorCode.getCode(), errorCode.getMessage(), data);
    }
}
