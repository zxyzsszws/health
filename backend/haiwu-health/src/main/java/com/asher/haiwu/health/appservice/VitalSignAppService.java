package com.asher.haiwu.health.appservice;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.health.dto.VitalRecordCreateRequest;
import com.asher.haiwu.health.entity.HealthProfile;
import com.asher.haiwu.health.entity.VitalSignRecord;
import com.asher.haiwu.health.mapper.VitalSignRecordMapper;
import com.asher.haiwu.health.service.VitalSignRecordService;
import com.asher.haiwu.health.support.DisplaySupport;
import com.asher.haiwu.health.support.HealthConstants;
import com.asher.haiwu.health.support.ProfileResolver;
import com.asher.haiwu.health.support.VitalThresholdSupport;
import com.asher.haiwu.health.vo.VitalCardListVO;
import com.asher.haiwu.health.vo.VitalCardVO;
import com.asher.haiwu.health.vo.VitalPointVO;
import com.asher.haiwu.health.vo.VitalRecordVO;
import com.asher.haiwu.health.vo.VitalTrendVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 体征记录：仪表盘五卡、趋势点列、明细分页、单条与批量录入、删除（API接口文档.md §4.3.2）。
 *
 * <p><b>查询期计算 vs 写入期计算</b>：{@code abnormal_state} 在写入时算好落库（列有 CHECK，且
 * 明细页也要用）；{@code prev}/{@code delta}/{@code trend} 只在卡片上出现，查询期现算
 * ——实体注释原文「delta 与 trend 由查询期计算，不落库」。
 *
 * <p><b>五卡固定返回 5 项</b>：即使某类型一条记录都没有也返回该卡（{@code value1=null}），
 * 前端不必再补空卡。顺序由 {@link HealthConstants#VITAL_TYPES} 定，不能按数据存在与否重排。
 *
 * <p>无档案时读接口返回空结构而不是 {@code 3001}：新用户打开仪表盘看到的应该是「还没有数据」，
 * 不是「档案不存在」的错误页。写接口必须 {@code 3001}——记录挂不到不存在的档案上。
 */
@Service
@RequiredArgsConstructor
public class VitalSignAppService {

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("MM-dd");

    private final VitalSignRecordService vitalSignRecordService;
    private final VitalSignRecordMapper vitalSignRecordMapper;
    private final ProfileResolver profileResolver;

    /**
     * §4.3.2 仪表盘五卡。
     *
     * <p>一次窗口函数查出「每类型最新两条 + 该类型总数」，而不是 5 类型 × 2 次往返。
     */
    public VitalCardListVO cards(Long userId) {
        HealthProfile profile = profileResolver.find(userId);
        if (profile == null) {
            return emptyCards();
        }
        List<VitalSignRecordMapper.LatestRow> rows = vitalSignRecordMapper.latestTwoPerType(profile.getId());

        // type → [最新, 上一次]
        Map<String, VitalSignRecordMapper.LatestRow> latest = new HashMap<>();
        Map<String, VitalSignRecordMapper.LatestRow> previous = new HashMap<>();
        Map<String, Long> counts = new HashMap<>();
        for (VitalSignRecordMapper.LatestRow row : rows) {
            counts.put(row.getType(), row.getCnt());
            if (row.getRn() != null && row.getRn() == 1) {
                latest.put(row.getType(), row);
            } else if (row.getRn() != null && row.getRn() == 2) {
                previous.put(row.getType(), row);
            }
        }

        List<VitalCardVO> cards = new ArrayList<>(HealthConstants.VITAL_TYPES.size());
        for (String type : HealthConstants.VITAL_TYPES) {
            cards.add(toCard(type, latest.get(type), previous.get(type), counts.get(type)));
        }
        VitalCardListVO vo = new VitalCardListVO();
        vo.setRecords(cards);
        return vo;
    }

    /**
     * §4.3.2 趋势点列，{@code days} 取 1–90（越界 {@code 400}），默认 14。
     *
     * <p>同类型同时刻允许多条（表无唯一键），这里按 {@code measured_at} 升序返回全部点，
     * 同日取哪一条由前端决定（§4.3.2 原文）。
     */
    public VitalTrendVO trend(Long userId, String type, Integer days) {
        String validType = requireType(type);
        int span = days == null ? HealthConstants.TREND_DEFAULT_DAYS : days;
        if (span < 1 || span > HealthConstants.TREND_MAX_DAYS) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                "days 需在 1–" + HealthConstants.TREND_MAX_DAYS + " 之间");
        }

        VitalTrendVO vo = new VitalTrendVO();
        vo.setType(validType);
        vo.setUnit(HealthConstants.VITAL_UNITS.get(validType));
        vo.setDays(span);

        HealthProfile profile = profileResolver.find(userId);
        if (profile == null) {
            vo.setPoints(List.of());
            return vo;
        }
        // 「最近 N 天」从今天 00:00 往前推 N-1 天，避免「14 天」被理解成 13.5 天
        LocalDateTime from = LocalDate.now().minusDays(span - 1L).atStartOfDay();
        List<VitalSignRecord> records = vitalSignRecordService.list(
            Wrappers.<VitalSignRecord>lambdaQuery()
                .eq(VitalSignRecord::getHealthProfileId, profile.getId())
                .eq(VitalSignRecord::getType, validType)
                .ge(VitalSignRecord::getMeasuredAt, from)
                .orderByAsc(VitalSignRecord::getMeasuredAt)
                .orderByAsc(VitalSignRecord::getId));

        List<VitalPointVO> points = new ArrayList<>(records.size());
        for (VitalSignRecord record : records) {
            VitalPointVO point = new VitalPointVO();
            point.setMeasuredAt(record.getMeasuredAt());
            point.setDay(record.getMeasuredAt() == null ? null : record.getMeasuredAt().format(DAY_FORMAT));
            point.setValue1(record.getValue1());
            point.setValue2(record.getValue2());
            points.add(point);
        }
        vo.setPoints(points);
        return vo;
    }

    /** §4.3.2 明细分页，排序 {@code measured_at DESC, id DESC}；无档案返回空分页。 */
    public PageResult<VitalRecordVO> list(Long userId, String type, LocalDate startDate, LocalDate endDate,
        int page, int pageSize) {
        HealthProfile profile = profileResolver.find(userId);
        if (profile == null) {
            return PageResult.of(0, page, pageSize, List.of());
        }
        LambdaQueryWrapper<VitalSignRecord> wrapper = Wrappers.<VitalSignRecord>lambdaQuery()
            .eq(VitalSignRecord::getHealthProfileId, profile.getId());
        if (type != null && !type.isBlank()) {
            wrapper.eq(VitalSignRecord::getType, requireType(type));
        }
        if (startDate != null) {
            wrapper.ge(VitalSignRecord::getMeasuredAt, startDate.atStartOfDay());
        }
        if (endDate != null) {
            // 结束日是「含当天」：用次日 00:00 开区间，避免漏掉 23:59 的测量
            wrapper.lt(VitalSignRecord::getMeasuredAt, endDate.plusDays(1).atStartOfDay());
        }
        wrapper.orderByDesc(VitalSignRecord::getMeasuredAt).orderByDesc(VitalSignRecord::getId);

        Page<VitalSignRecord> result = vitalSignRecordService.page(Page.of(page, pageSize), wrapper);
        List<VitalRecordVO> records = new ArrayList<>(result.getRecords().size());
        for (VitalSignRecord record : result.getRecords()) {
            records.add(toRecordVO(record));
        }
        return PageResult.of(result.getTotal(), page, pageSize, records);
    }

    /** §4.3.2 单条录入。 */
    @Transactional
    public VitalRecordVO create(Long userId, VitalRecordCreateRequest request) {
        HealthProfile profile = profileResolver.require(userId);
        VitalSignRecord record = build(profile.getId(), request);
        vitalSignRecordService.save(record);
        return toRecordVO(record);
    }

    /**
     * §4.3.2 批量录入（≤200）。**任一条非法整批拒绝**——同一个事务、不产生部分成功
     * （v1.5 只接受手工录入，部分成功的语义只会让前端更难解释「哪几条没进库」）。
     *
     * <p>先在内存里逐条校验再统一落库：这样第一条非法时连一条 INSERT 都不会发出，
     * 不必依赖回滚，也省掉一次无谓的往返。
     */
    @Transactional
    public int createBatch(Long userId, List<VitalRecordCreateRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "批量录入至少 1 条");
        }
        if (requests.size() > HealthConstants.VITAL_BATCH_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                "批量录入最多 " + HealthConstants.VITAL_BATCH_MAX + " 条");
        }
        HealthProfile profile = profileResolver.require(userId);

        List<VitalSignRecord> records = new ArrayList<>(requests.size());
        for (VitalRecordCreateRequest request : requests) {
            records.add(build(profile.getId(), request));
        }
        vitalSignRecordService.saveBatch(records);
        return records.size();
    }

    /**
     * §4.3.2 删除自己的记录。
     *
     * <p>删除条件同时带 {@code health_profile_id}：不查一次「是不是我的」再删，而是让
     * {@code WHERE} 本身成为归属校验——别人的记录删不动，且不泄露「这条 id 存在但属于别人」。
     */
    @Transactional
    public void delete(Long userId, Long id) {
        HealthProfile profile = profileResolver.require(userId);
        boolean removed = vitalSignRecordService.remove(Wrappers.<VitalSignRecord>lambdaQuery()
            .eq(VitalSignRecord::getId, id)
            .eq(VitalSignRecord::getHealthProfileId, profile.getId()));
        if (!removed) {
            throw new BizException(ErrorCode.NOT_FOUND, "体征记录不存在");
        }
    }

    // ------------------------------------------------------------------ 组装

    private VitalCardListVO emptyCards() {
        List<VitalCardVO> cards = new ArrayList<>(HealthConstants.VITAL_TYPES.size());
        for (String type : HealthConstants.VITAL_TYPES) {
            cards.add(toCard(type, null, null, 0L));
        }
        VitalCardListVO vo = new VitalCardListVO();
        vo.setRecords(cards);
        return vo;
    }

    private VitalCardVO toCard(String type, VitalSignRecordMapper.LatestRow current,
        VitalSignRecordMapper.LatestRow prev, Long count) {
        VitalCardVO card = new VitalCardVO();
        card.setType(type);
        card.setLabel(HealthConstants.VITAL_LABELS.get(type));
        card.setUnit(HealthConstants.VITAL_UNITS.get(type));
        card.setRecordCount(count == null ? 0 : count.intValue());
        if (current == null) {
            // 无数据也返回该卡：value1 为 null，前端渲染「暂无记录」
            return card;
        }
        card.setValue1(current.getValue1());
        card.setValue2(current.getValue2());
        card.setDisplayValue(DisplaySupport.displayValue(type, current.getValue1(), current.getValue2()));
        card.setMeasuredAt(current.getMeasuredAt());
        card.setAbnormalState(current.getAbnormalState());
        card.setNote(VitalThresholdSupport.note(type, current.getAbnormalState()));

        if (prev != null) {
            card.setPrevValue1(prev.getValue1());
            card.setPrevValue2(prev.getValue2());
            BigDecimal delta1 = DisplaySupport.delta(current.getValue1(), prev.getValue1());
            card.setDelta1(delta1);
            card.setDelta2(DisplaySupport.delta(current.getValue2(), prev.getValue2()));
            card.setTrend(DisplaySupport.trend(type, delta1));
        }
        // 只有一条记录时 prev/delta/trend 全为 null：没有参照就没有趋势
        return card;
    }

    private VitalRecordVO toRecordVO(VitalSignRecord record) {
        VitalRecordVO vo = new VitalRecordVO();
        vo.setId(record.getId());
        vo.setType(record.getType());
        vo.setLabel(HealthConstants.VITAL_LABELS.get(record.getType()));
        vo.setUnit(record.getUnit());
        vo.setValue1(record.getValue1());
        vo.setValue2(record.getValue2());
        vo.setDisplayValue(DisplaySupport.displayValue(record.getType(), record.getValue1(), record.getValue2()));
        vo.setMeasuredAt(record.getMeasuredAt());
        vo.setAbnormalState(record.getAbnormalState());
        vo.setSource(record.getSource());
        vo.setRemark(record.getRemark());
        vo.setCreatedAt(record.getCreatedAt());
        return vo;
    }

    // ------------------------------------------------------------------ 校验

    /**
     * 把请求转成实体并完成全部跨字段校验。
     *
     * <p>错误码分配（§4.3.2）：类型不在五值内 → {@code 3101}；非血压类型传了 {@code value2}
     * 或血压缺舒张压 → {@code 3102}；测量时间晚于当前或早于 5 年前 → {@code 3103}；
     * {@code source} 非 {@code manual} → {@code 8206}（设备与导入未接入）。
     */
    private VitalSignRecord build(Long profileId, VitalRecordCreateRequest request) {
        String type = requireType(request.getType());

        if (request.getValue1() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "数值必填");
        }
        boolean bloodPressure = HealthConstants.VITAL_BLOOD_PRESSURE.equals(type);
        if (bloodPressure && request.getValue2() == null) {
            throw new BizException(ErrorCode.VITAL_VALUE2_INVALID, "血压需同时填写收缩压与舒张压");
        }
        if (!bloodPressure && request.getValue2() != null) {
            throw new BizException(ErrorCode.VITAL_VALUE2_INVALID);
        }

        String expectedUnit = HealthConstants.VITAL_UNITS.get(type);
        if (!expectedUnit.equals(request.getUnit() == null ? null : request.getUnit().trim())) {
            throw new BizException(ErrorCode.BAD_REQUEST, type + " 的单位应为 " + expectedUnit);
        }

        LocalDateTime measuredAt = request.getMeasuredAt();
        LocalDateTime now = LocalDateTime.now();
        if (measuredAt.isAfter(now)) {
            throw new BizException(ErrorCode.VITAL_MEASURED_AT_INVALID);
        }
        if (measuredAt.isBefore(now.minusYears(HealthConstants.MEASURED_AT_MAX_YEARS_AGO))) {
            throw new BizException(ErrorCode.VITAL_MEASURED_AT_INVALID,
                "测量时间不得早于 " + HealthConstants.MEASURED_AT_MAX_YEARS_AGO + " 年前");
        }

        String source = request.getSource() == null || request.getSource().isBlank()
            ? HealthConstants.VITAL_SOURCE_MANUAL
            : request.getSource().trim();
        if (!HealthConstants.VITAL_SOURCE_MANUAL.equals(source)) {
            throw new BizException(ErrorCode.DATA_SOURCE_NOT_ENABLED);
        }

        VitalSignRecord record = new VitalSignRecord();
        record.setHealthProfileId(profileId);
        record.setType(type);
        record.setValue1(request.getValue1());
        record.setValue2(request.getValue2());
        record.setUnit(expectedUnit);
        record.setAbnormalState(VitalThresholdSupport.judge(type, request.getValue1(), request.getValue2()));
        record.setSource(source);
        record.setAiSuggested(0);
        record.setRemark(trimToNull(request.getRemark()));
        record.setMeasuredAt(measuredAt);
        return record;
    }

    private static String requireType(String type) {
        String trimmed = type == null ? null : type.trim();
        if (trimmed == null || !HealthConstants.VITAL_TYPE_SET.contains(trimmed)) {
            throw new BizException(ErrorCode.VITAL_TYPE_INVALID);
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
