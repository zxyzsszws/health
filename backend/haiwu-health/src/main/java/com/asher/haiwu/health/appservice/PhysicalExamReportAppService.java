package com.asher.haiwu.health.appservice;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.health.dto.ExamReportSaveRequest;
import com.asher.haiwu.health.entity.ExamItemResult;
import com.asher.haiwu.health.entity.HealthProfile;
import com.asher.haiwu.health.entity.PhysicalExamReport;
import com.asher.haiwu.health.service.ExamItemResultService;
import com.asher.haiwu.health.service.PhysicalExamReportService;
import com.asher.haiwu.health.support.HealthConstants;
import com.asher.haiwu.health.support.ProfileResolver;
import com.asher.haiwu.health.vo.ExamItemVO;
import com.asher.haiwu.health.vo.ExamReportCardVO;
import com.asher.haiwu.health.vo.ExamReportDetailVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 体检报告的列表 / 详情 / 录入 / 修改 / 删除（API接口文档.md §4.3.3）。
 *
 * <p><b>{@code itemCount}/{@code abnormalCount} 是聚合回写列</b>：列表读它们而不
 * {@code COUNT} 子表。写入指标项时由本服务在**同一事务内**重算并回写——所以这两个数永远不会
 * 落后于子表，除非有人绕过服务直接改库。
 *
 * <p><b>PUT 只允许 {@code source='manual'}</b>：OCR/导入生成的报告重算指标项会与原始解析结果
 * 打架，v1.5 里这类报告本来也产生不出来（{@code 8212}），限制只是把「以后」也一并挡住。
 *
 * <p>删除报告靠 {@code fk_exam_item_report ... ON DELETE CASCADE} 带走指标项，本服务不手动删子表
 * ——手动删会和数据库的级联各删一遍，且漏掉任一处就留下孤儿行。
 */
@Service
@RequiredArgsConstructor
public class PhysicalExamReportAppService {

    /** 异常标记里除 normal 以外的三个值都计入 {@code abnormalCount}。 */
    private static final String FLAG_NORMAL = "normal";

    private final PhysicalExamReportService physicalExamReportService;
    private final ExamItemResultService examItemResultService;
    private final ProfileResolver profileResolver;

    /** §4.3.3 列表，排序 {@code report_date DESC, id DESC}；无档案返回空分页。 */
    public PageResult<ExamReportCardVO> list(Long userId, int page, int pageSize) {
        HealthProfile profile = profileResolver.find(userId);
        if (profile == null) {
            return PageResult.of(0, page, pageSize, List.of());
        }
        Page<PhysicalExamReport> result = physicalExamReportService.page(Page.of(page, pageSize),
            Wrappers.<PhysicalExamReport>lambdaQuery()
                .eq(PhysicalExamReport::getHealthProfileId, profile.getId())
                .orderByDesc(PhysicalExamReport::getReportDate)
                .orderByDesc(PhysicalExamReport::getId));

        List<ExamReportCardVO> records = new ArrayList<>(result.getRecords().size());
        for (PhysicalExamReport report : result.getRecords()) {
            records.add(toCard(report));
        }
        return PageResult.of(result.getTotal(), page, pageSize, records);
    }

    /** §4.3.3 详情（含全部指标项），按 {@code sort_order, id} 升序；不存在或非本人 → {@code 3201}。 */
    public ExamReportDetailVO detail(Long userId, Long id) {
        HealthProfile profile = profileResolver.require(userId);
        return detailOf(profile.getId(), id);
    }

    /** 已解析出 profileId 时的详情组装（写接口内部复用，避免再查一次档案）。 */
    private ExamReportDetailVO detailOf(Long profileId, Long id) {
        PhysicalExamReport report = requireOwned(profileId, id);

        ExamReportDetailVO vo = new ExamReportDetailVO();
        fillCard(vo, report);
        vo.setConclusion(report.getConclusion());
        vo.setParsedAt(report.getParsedAt());

        List<ExamItemResult> items = examItemResultService.list(Wrappers.<ExamItemResult>lambdaQuery()
            .eq(ExamItemResult::getReportId, report.getId())
            .orderByAsc(ExamItemResult::getSortOrder)
            .orderByAsc(ExamItemResult::getId));
        List<ExamItemVO> itemVOs = new ArrayList<>(items.size());
        for (ExamItemResult item : items) {
            itemVOs.add(toItemVO(item));
        }
        vo.setItems(itemVOs);
        return vo;
    }

    /**
     * §4.3.3 录入。
     *
     * <p>{@code source} 固定 {@code manual}、{@code parseStatus} 直接 {@code parsed}
     * （没有真实解析过程，OCR/导入走 {@code 8212}）。{@code parsedAt} 取当前时间，
     * 表示「这份数据在此时可读」。
     */
    @Transactional
    public ExamReportDetailVO create(Long userId, ExamReportSaveRequest request) {
        HealthProfile profile = profileResolver.require(userId);
        List<ExamReportSaveRequest.ExamItemSaveRequest> items = validateItems(request.getItems());

        PhysicalExamReport report = new PhysicalExamReport();
        report.setHealthProfileId(profile.getId());
        report.setReportNo(trimToNull(request.getReportNo()));
        report.setHospital(trimToNull(request.getHospital()));
        report.setReportDate(request.getReportDate());
        report.setSummary(request.getSummary());
        report.setConclusion(request.getConclusion());
        report.setSource(HealthConstants.REPORT_SOURCE_MANUAL);
        report.setParseStatus(HealthConstants.REPORT_PARSE_STATUS_PARSED);
        report.setParsedAt(LocalDateTime.now());
        // 先写 0，落库后按实际指标项重算回写——避免「插入时还没子表」这个中间态对外可见
        report.setItemCount(0);
        report.setAbnormalCount(0);

        try {
            physicalExamReportService.save(report);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.REPORT_NO_DUPLICATED);
        }

        List<ExamItemResult> saved = saveItems(profile.getId(), report.getId(), items);
        writebackCounts(report, saved);
        return detailOf(profile.getId(), report.getId());
    }

    /**
     * §4.3.3 修改。指标项是**整组替换**而不是逐项 diff：报告是一次性录入的整体，前端提交的
     * {@code items[]} 就是它期望的最终形态。先删后插让「删掉某项」「改某项简称」都自然成立，
     * 且不需要前端回传指标项的 {@code id}。
     */
    @Transactional
    public ExamReportDetailVO update(Long userId, Long id, ExamReportSaveRequest request) {
        HealthProfile profile = profileResolver.require(userId);
        PhysicalExamReport report = requireOwned(profile.getId(), id);
        if (!HealthConstants.REPORT_SOURCE_MANUAL.equals(report.getSource())) {
            throw new BizException(ErrorCode.REPORT_PARSE_NOT_ENABLED, "非手工录入的报告不支持修改");
        }
        List<ExamReportSaveRequest.ExamItemSaveRequest> items = validateItems(request.getItems());

        report.setReportNo(trimToNull(request.getReportNo()));
        report.setHospital(trimToNull(request.getHospital()));
        report.setReportDate(request.getReportDate());
        report.setSummary(request.getSummary());
        report.setConclusion(request.getConclusion());
        try {
            physicalExamReportService.updateById(report);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.REPORT_NO_DUPLICATED);
        }

        // 整组替换：旧指标项按 report_id 清掉，再按提交顺序重插
        examItemResultService.remove(Wrappers.<ExamItemResult>lambdaQuery()
            .eq(ExamItemResult::getReportId, report.getId()));
        List<ExamItemResult> saved = saveItems(profile.getId(), report.getId(), items);
        writebackCounts(report, saved);
        return detailOf(profile.getId(), report.getId());
    }

    /**
     * §4.3.3 删除。指标项由 {@code ON DELETE CASCADE} 带走；删除条件带
     * {@code health_profile_id}，别人的报告删不动。
     */
    @Transactional
    public void delete(Long userId, Long id) {
        HealthProfile profile = profileResolver.require(userId);
        boolean removed = physicalExamReportService.remove(Wrappers.<PhysicalExamReport>lambdaQuery()
            .eq(PhysicalExamReport::getId, id)
            .eq(PhysicalExamReport::getHealthProfileId, profile.getId()));
        if (!removed) {
            throw new BizException(ErrorCode.REPORT_NOT_FOUND);
        }
    }

    // ------------------------------------------------------------------ 子表

    private List<ExamItemResult> saveItems(Long profileId, Long reportId,
        List<ExamReportSaveRequest.ExamItemSaveRequest> items) {
        List<ExamItemResult> entities = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            ExamReportSaveRequest.ExamItemSaveRequest source = items.get(i);
            ExamItemResult entity = new ExamItemResult();
            entity.setReportId(reportId);
            entity.setHealthProfileId(profileId);
            entity.setItemGroup(trimToNull(source.getItemGroup()));
            entity.setItemName(source.getItemName().trim());
            entity.setShortName(source.getShortName().trim());
            entity.setItemValue(source.getItemValue().trim());
            entity.setUnit(trimToNull(source.getUnit()));
            entity.setRefText(trimToNull(source.getRefText()));
            entity.setNumericValue(source.getNumericValue());
            entity.setRefLow(source.getRefLow());
            entity.setRefHigh(source.getRefHigh());
            entity.setAbnormalFlag(source.getAbnormalFlag() == null || source.getAbnormalFlag().isBlank()
                ? FLAG_NORMAL
                : source.getAbnormalFlag().trim());
            // 未指定 sortOrder 时按提交顺序，保证展示顺序与录入顺序一致
            entity.setSortOrder(source.getSortOrder() == null ? i : source.getSortOrder());
            entity.setWesternInterpretation(source.getWesternInterpretation());
            entity.setTcmInterpretation(source.getTcmInterpretation());
            entities.add(entity);
        }
        if (!entities.isEmpty()) {
            examItemResultService.saveBatch(entities);
        }
        return entities;
    }

    /** 聚合回写：{@code itemCount} = 全部指标项，{@code abnormalCount} = 标记非 normal 的项。 */
    private void writebackCounts(PhysicalExamReport report, List<ExamItemResult> items) {
        int abnormal = 0;
        for (ExamItemResult item : items) {
            if (!FLAG_NORMAL.equals(item.getAbnormalFlag())) {
                abnormal++;
            }
        }
        physicalExamReportService.update(Wrappers.<PhysicalExamReport>lambdaUpdate()
            .eq(PhysicalExamReport::getId, report.getId())
            .set(PhysicalExamReport::getItemCount, items.size())
            .set(PhysicalExamReport::getAbnormalCount, abnormal));
        report.setItemCount(items.size());
        report.setAbnormalCount(abnormal);
    }

    // ------------------------------------------------------------------ 组装

    private PhysicalExamReport requireOwned(Long profileId, Long id) {
        PhysicalExamReport report = id == null ? null : physicalExamReportService.getById(id);
        if (report == null || !profileId.equals(report.getHealthProfileId())) {
            throw new BizException(ErrorCode.REPORT_NOT_FOUND);
        }
        return report;
    }

    private ExamReportCardVO toCard(PhysicalExamReport report) {
        ExamReportCardVO vo = new ExamReportCardVO();
        fillCard(vo, report);
        return vo;
    }

    private void fillCard(ExamReportCardVO vo, PhysicalExamReport report) {
        vo.setId(report.getId());
        vo.setReportNo(report.getReportNo());
        vo.setHospital(report.getHospital());
        vo.setReportDate(report.getReportDate());
        vo.setItemCount(report.getItemCount());
        vo.setAbnormalCount(report.getAbnormalCount());
        vo.setSummary(report.getSummary());
        vo.setSource(report.getSource());
        vo.setParseStatus(report.getParseStatus());
        vo.setCreatedAt(report.getCreatedAt());
    }

    private ExamItemVO toItemVO(ExamItemResult item) {
        ExamItemVO vo = new ExamItemVO();
        vo.setId(item.getId());
        vo.setItemGroup(item.getItemGroup());
        vo.setItemName(item.getItemName());
        vo.setShortName(item.getShortName());
        vo.setItemValue(item.getItemValue());
        vo.setUnit(item.getUnit());
        vo.setRefText(item.getRefText());
        vo.setNumericValue(item.getNumericValue());
        vo.setRefLow(item.getRefLow());
        vo.setRefHigh(item.getRefHigh());
        vo.setAbnormalFlag(item.getAbnormalFlag());
        vo.setSortOrder(item.getSortOrder());
        vo.setWesternInterpretation(item.getWesternInterpretation());
        vo.setTcmInterpretation(item.getTcmInterpretation());
        return vo;
    }

    // ------------------------------------------------------------------ 校验

    /**
     * 指标项校验，统一 {@code 3203}。
     *
     * <p>三条：{@code itemName}/{@code shortName}/{@code itemValue} 必填；{@code shortName}
     * 同一报告内唯一（**服务层校验，无 uk**，§4.3.3）；{@code abnormalFlag} 四值白名单
     * ——越界给 {@code 400}（这是「参数格式错」而非「指标项缺内容」）。
     */
    private List<ExamReportSaveRequest.ExamItemSaveRequest> validateItems(
        List<ExamReportSaveRequest.ExamItemSaveRequest> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Set<String> shortNames = new HashSet<>();
        for (ExamReportSaveRequest.ExamItemSaveRequest item : items) {
            if (isBlank(item.getItemName()) || isBlank(item.getShortName()) || isBlank(item.getItemValue())) {
                throw new BizException(ErrorCode.REPORT_ITEM_INCOMPLETE);
            }
            if (!shortNames.add(item.getShortName().trim())) {
                throw new BizException(ErrorCode.REPORT_ITEM_INCOMPLETE,
                    "指标项简称「" + item.getShortName().trim() + "」重复");
            }
            if (!isBlank(item.getAbnormalFlag())
                && !HealthConstants.ABNORMAL_FLAGS.contains(item.getAbnormalFlag().trim())) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                    "abnormalFlag 只能为 normal/high/low/critical");
            }
        }
        return items;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
