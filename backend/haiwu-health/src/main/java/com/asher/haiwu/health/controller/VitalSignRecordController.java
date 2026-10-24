package com.asher.haiwu.health.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.health.appservice.VitalSignAppService;
import com.asher.haiwu.health.dto.VitalRecordBatchRequest;
import com.asher.haiwu.health.dto.VitalRecordCreateRequest;
import com.asher.haiwu.health.vo.VitalCardListVO;
import com.asher.haiwu.health.vo.VitalRecordVO;
import com.asher.haiwu.health.vo.VitalTrendVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 体征记录（API接口文档.md §4.3.2）：五卡、趋势、明细分页、单条/批量录入、删除。
 *
 * <p>读接口在无档案时返回空结构而不是 {@code 3001}：新用户打开仪表盘应看到「还没有数据」，
 * 不是错误页。写接口无档案 → {@code 3001}（记录挂不到不存在的档案上）。
 */
@RestController
@RequestMapping("/api/v1/health/vital-sign-record")
@RequiredArgsConstructor
public class VitalSignRecordController {

    private final VitalSignAppService vitalSignAppService;

    /** §4.3.2 仪表盘五卡；固定返回 5 项，无数据也返回（{@code value1=null}）。 */
    @GetMapping("/cards")
    @RequiresPermission("health:vital:view")
    public ApiResponse<VitalCardListVO> cards() {
        return ApiResponse.ok(vitalSignAppService.cards(
            UserContextInterceptor.current().requireUserId()));
    }

    /** §4.3.2 趋势点列；{@code days} 1–90，默认 14。 */
    @GetMapping("/trend")
    @RequiresPermission("health:vital:view")
    public ApiResponse<VitalTrendVO> trend(
        @RequestParam(required = false) String type,
        @RequestParam(required = false) Integer days) {
        return ApiResponse.ok(vitalSignAppService.trend(
            UserContextInterceptor.current().requireUserId(), type, days));
    }

    /** §4.3.2 明细分页，排序 {@code measured_at DESC, id DESC}；日期区间含结束日当天。 */
    @GetMapping
    @RequiresPermission("health:vital:view")
    public ApiResponse<PageResult<VitalRecordVO>> list(
        @RequestParam(required = false) String type,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
        @Valid PageQuery pageQuery) {
        return ApiResponse.ok(vitalSignAppService.list(
            UserContextInterceptor.current().requireUserId(), type, startDate, endDate,
            pageQuery.getPage(), pageQuery.getPageSize()));
    }

    /** §4.3.2 单条录入。 */
    @PostMapping
    @RequiresPermission("health:vital:edit")
    public ApiResponse<VitalRecordVO> create(@Valid @RequestBody VitalRecordCreateRequest request) {
        return ApiResponse.ok(vitalSignAppService.create(
            UserContextInterceptor.current().requireUserId(), request));
    }

    /**
     * §4.3.2 批量录入（≤200）。任一条非法整批拒绝，不产生部分成功。
     *
     * <p>返回 {@code {created: n}} 而不是记录数组：批量录入的调用方（前端导入、将来的设备同步）
     * 关心的是「进了几条」，要读内容走分页接口。
     */
    @PostMapping("/batch")
    @RequiresPermission("health:vital:edit")
    public ApiResponse<Map<String, Integer>> createBatch(
        @Valid @RequestBody VitalRecordBatchRequest request) {
        int created = vitalSignAppService.createBatch(
            UserContextInterceptor.current().requireUserId(), request.getRecords());
        return ApiResponse.ok(Map.of("created", created));
    }

    /** §4.3.2 删除自己的记录；别人的记录删不动（{@code WHERE} 自带归属校验）。 */
    @DeleteMapping("/{id}")
    @RequiresPermission("health:vital:edit")
    public ApiResponse<Void> delete(@PathVariable("id") Long id) {
        vitalSignAppService.delete(UserContextInterceptor.current().requireUserId(), id);
        return ApiResponse.ok(null);
    }
}
