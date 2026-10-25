package com.asher.haiwu.shop.advice;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * P5 · Sentinel 限流/熔断在本服务的收敛出口。
 *
 * <p>为什么单独一个 advice 而不是加进 {@code GlobalExceptionHandler}：那边全部处理器都是
 * HTTP 200（R1「业务结果一律 200」），而限流是 R1 明确划给「网关/基础设施故障」的那一类，
 * 要真实 429。混在一个类里会让「哪条分支给非 200」变成读注释才知道的隐藏规则。
 *
 * <p>{@code @Order(0)} 是必须的：{@code GlobalExceptionHandler} 有 {@code @ExceptionHandler
 * (Exception.class)} 的兜底，两个 advice 之间按顺序取第一个能匹配的处理器。不显式排前面，
 * 兜底分支就会先把 {@code BlockException} 吃成 {@code 500}——那正好把「限流」报成「服务坏了」。
 *
 * <p>响应包里的 {@code traceId} 由 {@code TraceIdResponseAdvice} 自动补（它是
 * {@code ResponseBodyAdvice}，对 {@code @ExceptionHandler} 的返回值同样生效），这里不手工塞。
 */
@Slf4j
@RestControllerAdvice
@Order(0)
public class ShopFlowBlockAdvice {

    @ExceptionHandler(BlockException.class)
    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    public ApiResponse<Void> handleBlocked(BlockException ex) {
        // 规则详情在 ex.getRule() 里，只打类名与资源名：限流是常态事件，
        // 打整条规则会让日志被高 QPS 下的拒绝刷屏。
        log.warn("Sentinel 限流/降级命中 rule={} type={}",
            ex.getRule() == null ? "-" : ex.getRule().getResource(),
            ex.getClass().getSimpleName());
        return ApiResponse.fail(ErrorCode.TOO_MANY_REQUESTS.getCode(),
            ErrorCode.TOO_MANY_REQUESTS.getMessage());
    }
}
