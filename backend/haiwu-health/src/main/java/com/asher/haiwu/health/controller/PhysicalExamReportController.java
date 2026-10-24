package com.asher.haiwu.health.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.health.appservice.PhysicalExamReportAppService;
import com.asher.haiwu.health.dto.ExamReportSaveRequest;
import com.asher.haiwu.health.vo.ExamReportCardVO;
import com.asher.haiwu.health.vo.ExamReportDetailVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 体检报告与指标项（API接口文档.md §4.3.3）。
 *
 * <p>指标项**不单独登记资源**（§4.3 原文「不登记 {@code /api/v1/health/exam-item-result}」），
 * 只随报告详情返回；因此本控制器没有子资源路由，指标项的生命周期完全由报告决定
 * （删除靠 {@code ON DELETE CASCADE}）。
 */
@RestController
@RequestMapping("/api/v1/health/physical-exam-report")
@RequiredArgsConstructor
public class PhysicalExamReportController {

    private final PhysicalExamReportAppService physicalExamReportAppService;

    /** §4.3.3 列表，排序 {@code report_date DESC, id DESC}；无档案返回空分页。 */
    @GetMapping
    @RequiresPermission("health:report:view")
    public ApiResponse<PageResult<ExamReportCardVO>> list(@Valid PageQuery pageQuery) {
        return ApiResponse.ok(physicalExamReportAppService.list(
            UserContextInterceptor.current().requireUserId(),
            pageQuery.getPage(), pageQuery.getPageSize()));
    }

    /** §4.3.3 详情（含全部指标项）；不存在或非本人 → {@code 3201}。 */
    @GetMapping("/{id}")
    @RequiresPermission("health:report:view")
    public ApiResponse<ExamReportDetailVO> detail(@PathVariable("id") Long id) {
        return ApiResponse.ok(physicalExamReportAppService.detail(
            UserContextInterceptor.current().requireUserId(), id));
    }

    /** §4.3.3 录入；{@code source=manual}、{@code parseStatus=parsed}，计数由服务端算。 */
    @PostMapping
    @RequiresPermission("health:report:edit")
    public ApiResponse<ExamReportDetailVO> create(@Valid @RequestBody ExamReportSaveRequest request) {
        return ApiResponse.ok(physicalExamReportAppService.create(
            UserContextInterceptor.current().requireUserId(), request));
    }

    /** §4.3.3 修改（仅 {@code source='manual'}）；指标项整组替换。 */
    @PutMapping("/{id}")
    @RequiresPermission("health:report:edit")
    public ApiResponse<ExamReportDetailVO> update(@PathVariable("id") Long id,
        @Valid @RequestBody ExamReportSaveRequest request) {
        return ApiResponse.ok(physicalExamReportAppService.update(
            UserContextInterceptor.current().requireUserId(), id, request));
    }

    /** §4.3.3 删除；指标项由 {@code ON DELETE CASCADE} 带走。 */
    @DeleteMapping("/{id}")
    @RequiresPermission("health:report:edit")
    public ApiResponse<Void> delete(@PathVariable("id") Long id) {
        physicalExamReportAppService.delete(UserContextInterceptor.current().requireUserId(), id);
        return ApiResponse.ok(null);
    }
}
