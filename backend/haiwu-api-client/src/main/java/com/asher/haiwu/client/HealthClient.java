package com.asher.haiwu.client;

import org.springframework.cloud.openfeign.FeignClient;

/**
 * 健康档案存在性校验与体质判定结果回写。
 *
 * 方法签名待 API接口文档.md 定稿后补充；DTO 放 com.asher.haiwu.client.dto，禁止复用服务内部实体。
 */
@FeignClient(name = "haiwu-health", contextId = "healthClient")
public interface HealthClient {
}
