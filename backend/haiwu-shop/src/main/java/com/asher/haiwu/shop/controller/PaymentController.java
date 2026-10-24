package com.asher.haiwu.shop.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.shop.appservice.PaymentAppService;
import com.asher.haiwu.shop.dto.MockNotifyRequest;
import com.asher.haiwu.shop.dto.PaymentNotifyRequest;
import com.asher.haiwu.shop.dto.PrepayRequest;
import com.asher.haiwu.shop.vo.PaymentStatusVO;
import com.asher.haiwu.shop.vo.PrepayVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 支付（API接口文档.md §4.2.12）。
 *
 * <p>{@code /notify} 是渠道回调，**免鉴权**（网关白名单）——回调方没有用户令牌，身份靠
 * {@code out_trade_no} + 金额比对，v1.5 不验签（{@code 8215}）。{@code /mock-notify} 反过来是
 * 本人接口：模拟的是「我这个用户付了这一单」，因此必须带登录态。
 */
@RestController
@RequestMapping("/api/v1/shop/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentAppService paymentAppService;

    @PostMapping("/prepay")
    @RequiresPermission("shop:payment:prepay")
    public ApiResponse<PrepayVO> prepay(@Valid @RequestBody PrepayRequest request) {
        return ApiResponse.ok(paymentAppService.prepay(
            UserContextInterceptor.current().requireUserId(), request));
    }

    /** 支付状态轮询；无支付记录时 {@code data: null}（不报错）。 */
    @GetMapping("/{orderId}")
    @RequiresPermission("shop:payment:view")
    public ApiResponse<PaymentStatusVO> status(@PathVariable Long orderId) {
        return ApiResponse.ok(paymentAppService.status(
            UserContextInterceptor.current().requireUserId(), orderId));
    }

    /** 渠道异步回调：幂等 + 金额校验，重复投递不重复记账。 */
    @PostMapping("/notify")
    public ApiResponse<Void> notify(@Valid @RequestBody PaymentNotifyRequest request) {
        paymentAppService.notify(request);
        return ApiResponse.ok(null);
    }

    /** 模拟支付成功；{@code haiwu.mock-pay.enabled=false} 时等同接口不存在。 */
    @PostMapping("/mock-notify")
    @RequiresPermission("shop:payment:mock")
    public ApiResponse<Void> mockNotify(@Valid @RequestBody MockNotifyRequest request) {
        paymentAppService.mockNotify(UserContextInterceptor.current().requireUserId(),
            request.getOrderId());
        return ApiResponse.ok(null);
    }
}
