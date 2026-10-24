package com.asher.haiwu.shop.controller;

import com.asher.haiwu.client.dto.OrderCountVO;
import com.asher.haiwu.client.dto.ProductBriefVO;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.shop.appservice.OrderAppService;
import com.asher.haiwu.shop.appservice.ProductAppService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口（API接口文档.md §5.1/§5.4），实现 {@code ShopClient} 的方法对应的路由。
 *
 * <p>三条约束（§5.1）：路径 {@code /internal/v1/**} 不带服务段、不经网关路由（网关只匹配
 * {@code /api/v1/**}）；{@code X-Internal-Token} 由 {@code InternalTokenFilter} 把守（缺失/不匹配
 * → HTTP 403）；操作对象一律是显式 {@code userId} 入参，**不读 {@code X-User-Id}**——调用方是服务，
 * 网关注入的头在这条链路上没有语义。
 *
 * <p>不直接 {@code implements ShopClient}：Feign 接口上的 {@code @FeignClient} 注解会被 Spring MVC
 * 的注解解析连带读起（{@code name}/{@code contextId} 等属性对控制器无意义），方法签名与路径逐一对齐
 * 即可，契约由 {@code ShopClient} 本身约束两端（与 {@code InternalUserController} 同一写法）。
 */
@RestController
@RequiredArgsConstructor
public class InternalShopController {

    private final OrderAppService orderAppService;
    private final ProductAppService productAppService;
    private final com.asher.haiwu.shop.appservice.ShopBriefAppService shopBriefAppService;

    @GetMapping("/internal/v1/shops/brief")
    public ApiResponse<List<com.asher.haiwu.client.dto.ShopBriefVO>> shopBrief(@RequestParam List<Long> shopIds) {
        return ApiResponse.ok(shopBriefAppService.brief(shopIds));
    }

    /** #6 个人中心的订单计数（§5.4）。只读，允许调用方缓存 60 秒。 */
    @GetMapping("/internal/v1/orders/count/by-user")
    public ApiResponse<OrderCountVO> orderCount(@RequestParam("userId") Long userId) {
        return ApiResponse.ok(orderAppService.orderCount(userId));
    }

    /**
     * #4/#5 商品与 SKU 摘要（§5.4）：补名称、价格、规格文本与下架标记。
     *
     * <p>下架商品**照样返回**且 {@code offShelf=true}；不存在的 id 不出现在结果里。
     * {@code skuIds} 可省略，省略时每个商品取最低价 SKU。
     */
    @GetMapping("/internal/v1/products/brief")
    public ApiResponse<List<ProductBriefVO>> productBrief(
        @RequestParam("productIds") List<Long> productIds,
        @RequestParam(value = "skuIds", required = false) List<Long> skuIds) {
        return ApiResponse.ok(productAppService.productBrief(productIds, skuIds));
    }
}
