package com.asher.haiwu.client;

import org.springframework.cloud.openfeign.FeignClient;

/**
 * 商品与 SKU 的只读校验（社区关联商品卡片、方案选品、收藏失效标记），以及个人中心的订单计数。
 *
 * 方法签名待 API接口文档.md 定稿后补充；DTO 放 com.asher.haiwu.client.dto，禁止复用服务内部实体。
 */
@FeignClient(name = "haiwu-shop", contextId = "shopClient")
public interface ShopClient {
}
