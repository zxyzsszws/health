package com.asher.haiwu.client;

import org.springframework.cloud.openfeign.FeignClient;

/**
 * 校验用户可用性与收货地址，读写积分与成长值（路线 §3）。
 *
 * 方法签名待 API接口文档.md 定稿后补充；DTO 放 com.asher.haiwu.client.dto，禁止复用服务内部实体。
 */
@FeignClient(name = "haiwu-user", contextId = "userClient")
public interface UserClient {
}
