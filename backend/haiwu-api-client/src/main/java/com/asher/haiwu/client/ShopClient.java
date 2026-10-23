package com.asher.haiwu.client;

import com.asher.haiwu.client.dto.OrderCountVO;
import com.asher.haiwu.common.api.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 商品与 SKU 的只读校验（社区关联商品卡片、方案选品、收藏失效标记），以及个人中心的订单计数。
 *
 * <p>P2 只落了 #6 一条边（{@code user → shop} 订单计数，后端完整路线 §3）：`user → shop` 是这个方向
 * 上唯一的调用，用于个人中心一次性聚合「待付款/待发货/待收货」角标，省掉前端再发一次跨域请求。
 *
 * <p>#4（{@code community → shop} 的两个方法）属 P4，尚未登记实现——`haiwu-community` 目前没有
 * 任何 controller，届时随社区域一起补。契约形状已在 API接口文档.md §5.4 定稿，照抄即可。
 *
 * <p>调用方须带 {@code X-Internal-Token}（§5.1），缺失或不匹配即 HTTP 403 + {@code code 403}。
 */
@FeignClient(name = "haiwu-shop", contextId = "shopClient")
public interface ShopClient {

    /** #6 个人中心的订单计数；四项状态计数 + `total`，不含 `closed`（§5.4） */
    @GetMapping("/internal/v1/orders/count/by-user")
    ApiResponse<OrderCountVO> orderCount(@RequestParam("userId") Long userId);
}