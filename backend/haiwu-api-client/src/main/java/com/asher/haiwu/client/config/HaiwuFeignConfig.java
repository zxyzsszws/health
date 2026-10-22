package com.asher.haiwu.client.config;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Response;
import feign.codec.ErrorDecoder;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 的公共装配（API接口文档.md §5.1 第 6、7 行）。
 *
 * <p>错误透传：{@code code != 0} 抛 {@link BizException}，保留上游 message；禁止退化成
 * {@code FeignException} 后吞码（那会让 {@code 1307} 这类业务码在调用方变成 500）。
 *
 * <p>重试：保持 Feign 默认的 {@code Retryer.NEVER_RETRY}，本类**不注册** Retryer，
 * 写接口的任何重试交给状态机与补偿任务（§5.1 第 5 行）。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(ErrorDecoder.class)
public class HaiwuFeignConfig {

    @Bean
    public ErrorDecoder haiwuErrorDecoder(ObjectMapper objectMapper) {
        return new HaiwuErrorDecoder(objectMapper);
    }

    /**
     * 把上游的 {@code ApiResponse} 统一响应包解回业务码。
     * HTTP 403 且无响应体时（内部令牌不匹配）退化为 {@link ErrorCode#FORBIDDEN}。
     */
    static class HaiwuErrorDecoder implements ErrorDecoder {

        private final ObjectMapper objectMapper;

        HaiwuErrorDecoder(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public Exception decode(String methodKey, Response response) {
            int httpStatus = response.status();
            ApiResponse<?> body = readBody(response);
            if (body != null) {
                String message = body.getMessage() == null ? ErrorCode.INTERNAL_ERROR.getMessage() : body.getMessage();
                return new BizException(body.getCode(), message, body.getData());
            }
            if (httpStatus == 403) {
                return new BizException(ErrorCode.FORBIDDEN);
            }
            if (httpStatus == 401) {
                return new BizException(ErrorCode.UNAUTHORIZED);
            }
            return new BizException(ErrorCode.INTERNAL_ERROR,
                "调用 " + methodKey + " 失败，HTTP " + httpStatus);
        }

        private ApiResponse<?> readBody(Response response) {
            if (response.body() == null) {
                return null;
            }
            try (InputStream in = response.body().asInputStream()) {
                byte[] bytes = in.readAllBytes();
                if (bytes.length == 0) {
                    return null;
                }
                return objectMapper.readValue(bytes, ApiResponse.class);
            } catch (IOException notAnApiResponse) {
                return null;
            }
        }
    }
}