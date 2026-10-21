package com.asher.haiwu.client;

import org.springframework.cloud.openfeign.FeignClient;

/**
 * 用户主页的发帖与收藏计数。
 *
 * 方法签名待 API接口文档.md 定稿后补充；DTO 放 com.asher.haiwu.client.dto，禁止复用服务内部实体。
 */
@FeignClient(name = "haiwu-community", contextId = "communityClient")
public interface CommunityClient {
}
