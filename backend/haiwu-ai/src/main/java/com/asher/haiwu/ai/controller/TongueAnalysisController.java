package com.asher.haiwu.ai.controller;

import com.asher.haiwu.ai.appservice.TongueAnalysisAppService;
import com.asher.haiwu.ai.dto.AnalysisExecuteRequest;
import com.asher.haiwu.ai.vo.AnalysisExecuteVO;
import com.asher.haiwu.ai.vo.TongueAnalysisVO;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 问卷判定（API接口文档.md §4.4.2）：执行、最新、按 ID、按记录。
 *
 * <p>{@code GET /latest} 与 {@code GET /{id}} 是**报告页唯一数据源**；没有结果时返回
 * {@code code=0, data:null}（新用户首屏走空态），不是 {@code 5001}——{@code 5001} 只用于
 * 「按 ID 访问了一个不存在的分析」。
 *
 * <p>{@code execute} 响应是受理态快照（{@code analyzing}/25/{@code pollAfterMs}），不是最终结果：
 * 客户端随后轮询 {@code GET /api/v1/ai/tongue-record/{recordId}}。
 */
@RestController
@RequestMapping("/api/v1/ai/tongue-analysis")
@RequiredArgsConstructor
public class TongueAnalysisController {

    private final TongueAnalysisAppService tongueAnalysisAppService;

    /** §4.4.2 提交问卷，立即返回受理态。 */
    @PostMapping("/execute")
    @RequiresPermission("ai:tongue:execute")
    public ApiResponse<AnalysisExecuteVO> execute(@Valid @RequestBody AnalysisExecuteRequest request) {
        return ApiResponse.ok(tongueAnalysisAppService.execute(
            UserContextInterceptor.current().requireUserId(), request));
    }

    /** §4.4.2 最新一次分析；无结果 → {@code data:null}。 */
    @GetMapping("/latest")
    @RequiresPermission("ai:tongue:view")
    public ApiResponse<TongueAnalysisVO> latest() {
        return ApiResponse.ok(tongueAnalysisAppService.latest(
            UserContextInterceptor.current().requireUserId()));
    }

    /** §4.4.2 指定分析（{@code /ai/report/:id}）；不存在或非本人 → {@code 5001}。 */
    @GetMapping("/{id}")
    @RequiresPermission("ai:tongue:view")
    public ApiResponse<TongueAnalysisVO> detail(@PathVariable("id") Long id) {
        return ApiResponse.ok(tongueAnalysisAppService.detail(
            UserContextInterceptor.current().requireUserId(), id));
    }

    /** §4.4.2 按记录查；该记录尚未判定 → {@code data:null}。 */
    @GetMapping(params = "recordId")
    @RequiresPermission("ai:tongue:view")
    public ApiResponse<TongueAnalysisVO> byRecordId(@RequestParam("recordId") Long recordId) {
        return ApiResponse.ok(tongueAnalysisAppService.byRecordId(
            UserContextInterceptor.current().requireUserId(), recordId));
    }
}
