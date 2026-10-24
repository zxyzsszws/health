package com.asher.haiwu.client;

import com.asher.haiwu.client.dto.OrderCountVO;
import com.asher.haiwu.client.dto.ProductBriefVO;
import com.asher.haiwu.common.api.ApiResponse;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 商品与 SKU 的只读校验（社区关联商品卡片、调理方案选品、收藏失效标记），以及个人中心的订单计数。
 *
 * <p>已落地的边：P2 的 #6（{@code user → shop} 订单计数）、P3 的 #5（{@code health → shop}
 * 调理方案 {@code products_json} 渲染）。
 *
 * <p>{@code productBrief} 在 §5.4 里写在 #4（{@code community → shop}）名下，但 **#5 需要的是同一个
 * 方法**——两条边的语义完全一致（「给一组 productId/skuId，补名称价格、下架只标记不剔除」），
 * 为 #5 再造一个只差路径的孪生方法会让 shop 侧维护两份同样的查询。因此本方法**一次实现、两条边共用**，
 * 这也是 §5.2 封闭清单内允许的复用：没有新增调用边，只是让同一只读能力服务两条已登记的边。
 *
 * <p>{@code sellable}（#4 的收藏写库前校验）仍是 P4 的——P3 没有「写收藏」的调用方，提前声明
 * 会得到一个永远没人调、也永远没人实现的方法，反而让「调用矩阵是封闭清单」在代码里失去可读性。
 *
 * <p>调用方须带 {@code X-Internal-Token}（§5.1），缺失或不匹配即 HTTP 403 + {@code code 403}。
 */
@FeignClient(name = "haiwu-shop", contextId = "shopClient")
public interface ShopClient {

    @GetMapping("/internal/v1/shops/brief")
    ApiResponse<List<com.asher.haiwu.client.dto.ShopBriefVO>> shopBrief(@RequestParam("shopIds") List<Long> shopIds);

    /** #6 个人中心的订单计数；四项状态计数 + `total`，不含 `closed`（§5.4） */
    @GetMapping("/internal/v1/orders/count/by-user")
    ApiResponse<OrderCountVO> orderCount(@RequestParam("userId") Long userId);

    /**
     * #4/#5 商品与 SKU 摘要：给一组 id 补名称、价格、规格文本与下架标记。
     *
     * <p>下架商品**照样返回**且 {@code offShelf=true}（「失效项标注而非剔除」）。{@code productIds}
     * ≤50 个；{@code skuIds} 可省略——省略时每个商品取最低价 SKU。不存在的 id 不出现在返回列表里。
     */
    @GetMapping("/internal/v1/products/brief")
    ApiResponse<List<ProductBriefVO>> productBrief(@RequestParam("productIds") List<Long> productIds,
                                                   @RequestParam(value = "skuIds", required = false) List<Long> skuIds);
}
