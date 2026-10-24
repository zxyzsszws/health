package com.asher.haiwu.health.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.health.appservice.HealthProfileAppService;
import com.asher.haiwu.health.dto.HealthProfileSaveRequest;
import com.asher.haiwu.health.vo.HealthProfileVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 健康档案（API接口文档.md §4.3.1）。
 *
 * <p>三个接口都是「本人数据」：当前用户一律取自 {@code UserContextInterceptor}，**不接受请求体或
 * query 里的 {@code userId}**（越权防线，§2.2）。
 */
@RestController
@RequestMapping("/api/v1/health/health-profile")
@RequiredArgsConstructor
public class HealthProfileController {

    private final HealthProfileAppService healthProfileAppService;

    /** §4.3.1 建档，{@code uk_user_id} 幂等 upsert；已存在时返回现有档案，不报错。 */
    @PostMapping
    @RequiresPermission("health:profile:edit")
    public ApiResponse<HealthProfileVO> create(@Valid @RequestBody HealthProfileSaveRequest request) {
        return ApiResponse.ok(healthProfileAppService.create(
            UserContextInterceptor.current().requireUserId(), request));
    }

    /** §4.3.1 档案详情；无档案返回 {@code code=0, data:null}（**不报错**），前端据此走建档引导。 */
    @GetMapping("/me")
    @RequiresPermission("health:profile:view")
    public ApiResponse<HealthProfileVO> me() {
        return ApiResponse.ok(healthProfileAppService.me(
            UserContextInterceptor.current().requireUserId()));
    }

    /** §4.3.1 更新可编辑字段；体质四字段只读，只走内部回写接口。 */
    @PutMapping("/me")
    @RequiresPermission("health:profile:edit")
    public ApiResponse<HealthProfileVO> update(@Valid @RequestBody HealthProfileSaveRequest request) {
        return ApiResponse.ok(healthProfileAppService.update(
            UserContextInterceptor.current().requireUserId(), request));
    }
}
