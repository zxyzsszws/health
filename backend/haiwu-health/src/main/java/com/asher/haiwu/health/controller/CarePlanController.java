package com.asher.haiwu.health.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.health.appservice.CarePlanAppService;
import com.asher.haiwu.health.vo.CarePlanVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 调理方案（API接口文档.md §4.3.4）——**只读**。
 *
 * <p>方案的创建由 §4.4 分析完成后经内部接口 {@code POST /internal/v1/health/care-plan} 生成
 * （{@code source='ai_tongue'}）；运营手工方案 v1.5 未开通。因此这里没有 POST/PUT/DELETE
 * ——不是漏写，是 v1.5 的方案只能由体质判定产生。
 */
@RestController
@RequestMapping("/api/v1/health/care-plan")
@RequiredArgsConstructor
public class CarePlanController {

    private final CarePlanAppService carePlanAppService;

    /** §4.3.4 当前生效方案；无则 {@code data:null}（档案非 active 时也恒为 null）。 */
    @GetMapping("/active")
    @RequiresPermission("health:care-plan:view")
    public ApiResponse<CarePlanVO> active() {
        return ApiResponse.ok(carePlanAppService.active(
            UserContextInterceptor.current().requireUserId()));
    }

    /** §4.3.4 历史方案（含 {@code archived}）。 */
    @GetMapping
    @RequiresPermission("health:care-plan:view")
    public ApiResponse<PageResult<CarePlanVO>> list(@Valid PageQuery pageQuery) {
        return ApiResponse.ok(carePlanAppService.list(
            UserContextInterceptor.current().requireUserId(),
            pageQuery.getPage(), pageQuery.getPageSize()));
    }

    /** §4.3.4 详情。 */
    @GetMapping("/{id}")
    @RequiresPermission("health:care-plan:view")
    public ApiResponse<CarePlanVO> detail(@PathVariable("id") Long id) {
        return ApiResponse.ok(carePlanAppService.detail(
            UserContextInterceptor.current().requireUserId(), id));
    }
}
