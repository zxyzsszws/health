package com.asher.haiwu.web.advice;

import com.asher.haiwu.common.api.ApiResponse;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * R2：把 {@code TraceIdFilter} 写进 MDC 的 traceId 回填到统一响应包里。
 *
 * <p>现状是 {@code ApiResponse.traceId} 字段存在但 {@code ok()}/{@code fail()} 都不赋值，
 * 前端错误提示要展示它（§1.3），所以统一在这里补，业务代码不手工塞。
 */
@RestControllerAdvice
public class TraceIdResponseAdvice implements ResponseBodyAdvice<Object> {

    private static final String TRACE_ID = "traceId";

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof ApiResponse<?> apiResponse && apiResponse.getTraceId() == null) {
            apiResponse.setTraceId(resolveTraceId());
        }
        return body;
    }

    private String resolveTraceId() {
        String traceId = MDC.get(TRACE_ID);
        return traceId == null || traceId.isBlank()
            ? UUID.randomUUID().toString().replace("-", "")
            : traceId;
    }
}