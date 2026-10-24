package com.asher.haiwu.web.advice;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 把异常统一收敛成 ApiResponse，业务异常不吞栈、系统异常只记日志。
 *
 * <p>R1（§9 第 3 项）：**业务结果一律 HTTP 200，语义全在 body.code**。因此这里不再对参数校验与
 * 未知异常加 {@code @ResponseStatus}——让前端在 axios 的 resolve/reject 两条路径里二选一解析
 * {@code code} 不可靠。只有网关的 401/403 保留真实 HTTP 状态码。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public ApiResponse<Object> handleBiz(BizException ex) {
        return ApiResponse.fail(ex.getCode(), ex.getMessage(), ex.getData());
    }

    /**
     * 参数校验失败。{@code MethodArgumentNotValidException} 是 {@link BindException} 的子类，
     * 一个处理器同时覆盖 {@code @RequestBody} 与 query 对象的 {@code @Valid}。
     */
    @ExceptionHandler(BindException.class)
    public ApiResponse<Map<String, Object>> handleBind(BindException ex) {
        FieldError first = ex.getBindingResult().getFieldError();
        Map<String, Object> data = new LinkedHashMap<>();
        String message = ErrorCode.BAD_REQUEST.getMessage();
        if (first != null) {
            message = first.getDefaultMessage();
            data.put("field", first.getField());
            data.put("rule", first.getDefaultMessage());
        }
        return ApiResponse.fail(ErrorCode.BAD_REQUEST.getCode(), message, data);
    }

    /** 方法级 {@code @Validated} 的约束校验失败。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ApiResponse<Map<String, Object>> handleConstraint(ConstraintViolationException ex) {
        Map<String, Object> data = new LinkedHashMap<>();
        String message = ErrorCode.BAD_REQUEST.getMessage();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            message = violation.getMessage();
            data.put("field", String.valueOf(violation.getPropertyPath()));
            data.put("rule", violation.getMessage());
            break;
        }
        return ApiResponse.fail(ErrorCode.BAD_REQUEST.getCode(), message, data);
    }

    /** 必填 query 参数缺失（如分页少了必填项）。 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ApiResponse<Void> handleMissingParam(MissingServletRequestParameterException ex) {
        return ApiResponse.fail(ErrorCode.BAD_REQUEST.getCode(),
            ErrorCode.BAD_REQUEST.getMessage() + "：" + ex.getParameterName() + " 不能为空");
    }

    /** 路径/查询参数类型不匹配（如 {@code /region/{id}} 传了非数字）。 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ApiResponse<Void> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ApiResponse.fail(ErrorCode.BAD_REQUEST.getCode(),
            ErrorCode.BAD_REQUEST.getMessage() + "：" + ex.getName() + " 格式不正确");
    }

    /** 请求体不是合法 JSON 或不是可读的消息。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ApiResponse<Void> handleNotReadable(HttpMessageNotReadableException ex) {
        log.warn("unreadable request body: {}", ex.getMessage());
        return ApiResponse.fail(ErrorCode.BAD_REQUEST);
    }

    @ExceptionHandler({org.springframework.web.multipart.MaxUploadSizeExceededException.class,
        org.springframework.web.multipart.support.MissingServletRequestPartException.class})
    public ApiResponse<Void> handleMultipart(Exception ex) {
        return ApiResponse.fail(ErrorCode.BAD_REQUEST.getCode(), "请选择 JPEG/PNG 文件，最大 5 MiB");
    }

    @ExceptionHandler(Exception.class)
    public ApiResponse<Void> handleOther(Exception ex) {
        log.error("unhandled exception", ex);
        return ApiResponse.fail(ErrorCode.INTERNAL_ERROR);
    }
}
