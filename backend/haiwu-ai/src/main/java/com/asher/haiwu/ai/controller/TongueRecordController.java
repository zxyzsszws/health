package com.asher.haiwu.ai.controller;

import com.asher.haiwu.ai.appservice.TongueRecordAppService;
import com.asher.haiwu.ai.dto.TongueRecordCreateRequest;
import com.asher.haiwu.ai.vo.TongueRecordBriefVO;
import com.asher.haiwu.ai.vo.TongueRecordVO;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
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
 * 舌象记录（API接口文档.md §4.4.1）：建记录、状态轮询、历史分页。
 *
 * <p>三条路由都限本人：{@code userId} 只从 {@code X-User-Id} 取，路径与请求体里没有用户标识，
 * 别人的记录一律 {@code 5001}（与「不存在」同一码，不泄露存在性）。
 *
 * <p>读用 {@code ai:tongue:view}、写用 {@code ai:tongue:execute}（{@code PermissionCatalog}
 * §2.2 已登记）。建记录算「执行」而非「查看」——它是分析流程的第一步，只有具备判定权限的角色
 * 才该能开新测评。
 */
@RestController
@RequestMapping("/api/v1/ai/tongue-record")
@RequiredArgsConstructor
public class TongueRecordController {

    private final TongueRecordAppService tongueRecordAppService;

    /** §4.4.1 开始一次测评，建记录（{@code pending}/0）。 */
    @PostMapping
    @RequiresPermission("ai:tongue:execute")
    public ApiResponse<TongueRecordBriefVO> create(@Valid @RequestBody TongueRecordCreateRequest request) {
        return ApiResponse.ok(tongueRecordAppService.create(
            UserContextInterceptor.current().requireUserId(), request));
    }

    /** §4.4.1 状态轮询；客户端按 {@code pollAfterMs} 间隔调用直到 {@code analyzed}/{@code failed}。 */
    @GetMapping("/{id}")
    @RequiresPermission("ai:tongue:view")
    public ApiResponse<TongueRecordVO> detail(@PathVariable("id") Long id) {
        return ApiResponse.ok(tongueRecordAppService.detail(
            UserContextInterceptor.current().requireUserId(), id));
    }

    /** §4.4.1 历史列表，排序 {@code capture_time DESC, id DESC}。 */
    @GetMapping
    @RequiresPermission("ai:tongue:view")
    public ApiResponse<PageResult<TongueRecordVO>> list(@Valid PageQuery pageQuery) {
        return ApiResponse.ok(tongueRecordAppService.list(
            UserContextInterceptor.current().requireUserId(),
            pageQuery.getPage(), pageQuery.getPageSize()));
    }
}
