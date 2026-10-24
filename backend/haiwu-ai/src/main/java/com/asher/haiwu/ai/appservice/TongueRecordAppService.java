package com.asher.haiwu.ai.appservice;

import com.asher.haiwu.ai.dto.TongueRecordCreateRequest;
import com.asher.haiwu.ai.entity.TongueAnalysis;
import com.asher.haiwu.ai.entity.TongueRecord;
import com.asher.haiwu.ai.service.TongueAnalysisService;
import com.asher.haiwu.ai.service.TongueRecordService;
import com.asher.haiwu.ai.support.AiConstants;
import com.asher.haiwu.ai.support.JsonSupport;
import com.asher.haiwu.ai.vo.TongueRecordBriefVO;
import com.asher.haiwu.ai.vo.TongueRecordVO;
import com.asher.haiwu.client.HealthClient;
import com.asher.haiwu.client.dto.ProfileExistenceVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.common.exception.BizException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 舌象记录：建记录、状态轮询、历史分页（API接口文档.md §4.4.1）。
 *
 * <p><b>建记录必须先解析 {@code health_profile_id}</b>：{@code TONGUE_RECORD.health_profile_id}
 * 是 {@code NOT NULL}，而 ai 库与 health 库跨 schema（路线 §2 禁止直读），只能经 §5.2 #2 的
 * {@code HealthClient.profileExistence} 换。用户没有档案时**没有地方挂这一行**，只能 {@code 3001}
 * ——前端据此走建档引导（§4.3.1「{@code GET /health-profile/me} 无档案返回 {@code data:null}」同一语义）。
 *
 * <p><b>{@code analysisId} 是派生字段</b>：{@code TONGUE_ANALYSIS.tongue_record_id} 反查，
 * 由 {@code uk_tongue_record} 保证至多一条。列表页批量反查而不是逐条查——N 条记录 N 次往返
 * 会让历史页在记录变多后线性变慢。
 *
 * <p>归属校验一律 {@code 5001}：查别人的记录与查不存在的记录返回同一个码，不泄露存在性（§4.4.1）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TongueRecordAppService {

    private final TongueRecordService tongueRecordService;
    private final TongueAnalysisService tongueAnalysisService;
    private final HealthClient healthClient;
    private final JsonSupport jsonSupport;

    /**
     * §4.4.1 开始一次测评。
     *
     * <p>{@code imageFileId} 恒 {@link AiConstants#NO_IMAGE_FILE_ID}（R12），{@code captureSource}
     * 缺省 {@code camera}——CHECK 只允许 {@code camera}/{@code upload}，而「问卷自评记录」沿用它表示
     * 无真实图像。{@code sublingualFileId} 恒 {@code null}（同属未开通的图像能力）。
     *
     * <p><b>不标 {@code @Transactional}</b>：方法里先走一次 Feign（{@code profileExistence}），
     * 本地只有一条 {@code INSERT}。给方法加注解会把远程调用圈进本地事务，持有连接等网络
     * （{@code OrderAppService} 的取舍即此意）；单条插入本身就是原子的，不需要事务包装。
     */
    public TongueRecordBriefVO create(Long userId, TongueRecordCreateRequest request) {
        Long profileId = resolveProfileId(userId);

        LocalDateTime captureTime = request.getCaptureTime() == null
            ? LocalDateTime.now()
            : request.getCaptureTime();
        if (captureTime.isAfter(LocalDateTime.now())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "采集时间不能晚于当前时间");
        }

        String captureSource = trimToNull(request.getCaptureSource());
        if (captureSource == null) {
            captureSource = AiConstants.CAPTURE_SOURCE_CAMERA;
        } else if (!AiConstants.CAPTURE_SOURCES.contains(captureSource)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "采集方式只能为 camera/upload");
        }

        TongueRecord record = new TongueRecord();
        record.setUserId(userId);
        record.setHealthProfileId(profileId);
        record.setImageFileId(AiConstants.NO_IMAGE_FILE_ID);
        record.setCaptureTime(captureTime);
        record.setCaptureSource(captureSource);
        record.setDeviceInfo(resolveDeviceInfo(request));
        record.setEnvironmentJson(writeEnvironment(request.getEnvironment()));
        record.setStatus(AiConstants.STATUS_PENDING);
        record.setProgress(AiConstants.PROGRESS_PENDING);
        record.setRetryCount(0);
        tongueRecordService.save(record);

        return toBriefVO(record);
    }

    /** §4.4.1 状态轮询；不存在或非本人 → {@code 5001}。 */
    public TongueRecordVO detail(Long userId, Long id) {
        TongueRecord record = requireOwned(userId, id);
        TongueAnalysis analysis = findAnalysis(record.getId());
        return toVO(record, analysis == null ? null : analysis.getId());
    }

    /** §4.4.1 历史列表，排序 {@code capture_time DESC, id DESC}。 */
    public PageResult<TongueRecordVO> list(Long userId, long page, long pageSize) {
        Page<TongueRecord> result = tongueRecordService.page(Page.of(page, pageSize),
            Wrappers.<TongueRecord>lambdaQuery()
                .eq(TongueRecord::getUserId, userId)
                .orderByDesc(TongueRecord::getCaptureTime)
                .orderByDesc(TongueRecord::getId));

        Map<Long, Long> analysisIds = analysisIdsOf(result.getRecords());
        List<TongueRecordVO> records = new ArrayList<>(result.getRecords().size());
        for (TongueRecord record : result.getRecords()) {
            records.add(toVO(record, analysisIds.get(record.getId())));
        }
        return PageResult.of(result.getTotal(), page, pageSize, records);
    }

    // ------------------------------------------------------------------ 内部

    /**
     * {@code userId} → {@code health_profile_id}（§5.2 #2）。
     *
     * <p>无档案 → {@code 3001}。非 {@code active}（{@code merged}/{@code archived}）**照常允许建记录**
     * ——档案存在就有挂靠点，只是方案不生效（{@code ProfileExistenceVO} 的注释即此意）。
     */
    private Long resolveProfileId(Long userId) {
        List<ProfileExistenceVO> rows;
        try {
            rows = healthClient.profileExistence(List.of(userId)).getData();
        } catch (RuntimeException e) {
            log.warn("解析健康档案失败 userId={} err={}", userId, e.toString());
            throw new BizException(ErrorCode.PROFILE_NOT_FOUND);
        }
        if (rows == null || rows.isEmpty()) {
            throw new BizException(ErrorCode.PROFILE_NOT_FOUND);
        }
        for (ProfileExistenceVO row : rows) {
            if (row != null && userId.equals(row.getUserId())) {
                return row.getProfileId();
            }
        }
        throw new BizException(ErrorCode.PROFILE_NOT_FOUND);
    }

    /** 取自己的记录；不存在或不属于当前用户都报 {@code 5001}（不泄露他人数据存在性）。 */
    private TongueRecord requireOwned(Long userId, Long id) {
        TongueRecord record = id == null ? null : tongueRecordService.getById(id);
        if (record == null || !userId.equals(record.getUserId())) {
            throw new BizException(ErrorCode.ANALYSIS_NOT_FOUND);
        }
        return record;
    }

    /** 单条反查分析 ID（状态轮询用）。 */
    private TongueAnalysis findAnalysis(Long recordId) {
        return tongueAnalysisService.getOne(Wrappers.<TongueAnalysis>lambdaQuery()
            .eq(TongueAnalysis::getTongueRecordId, recordId)
            .last("LIMIT 1"));
    }

    /**
     * 批量反查 {@code recordId → analysisId}（列表用）。
     *
     * <p>一次 {@code IN} 查询替代 N 次单查：历史页一页最多 50 条，逐条查就是 50 次往返。
     */
    private Map<Long, Long> analysisIdsOf(List<TongueRecord> records) {
        if (records.isEmpty()) {
            return Map.of();
        }
        List<Long> recordIds = records.stream().map(TongueRecord::getId).toList();
        List<TongueAnalysis> analyses = tongueAnalysisService.list(
            Wrappers.<TongueAnalysis>lambdaQuery()
                .select(TongueAnalysis::getId, TongueAnalysis::getTongueRecordId)
                .in(TongueAnalysis::getTongueRecordId, recordIds));
        Map<Long, Long> map = new HashMap<>(analyses.size());
        for (TongueAnalysis analysis : analyses) {
            map.put(analysis.getTongueRecordId(), analysis.getId());
        }
        return map;
    }

    /** {@code device_info} 缺省取 {@code environment.device}；两者都空则存 {@code null}。 */
    private String resolveDeviceInfo(TongueRecordCreateRequest request) {
        String deviceInfo = trimToNull(request.getDeviceInfo());
        if (deviceInfo == null && request.getEnvironment() != null) {
            deviceInfo = trimToNull(request.getEnvironment().getDevice());
        }
        return deviceInfo;
    }

    /** 三项全空时不落 JSON：{@code environment_json} 可空，存 {@code "{}"} 只会让读侧多一个空对象分支。 */
    private String writeEnvironment(TongueRecordCreateRequest.Environment environment) {
        if (environment == null) {
            return null;
        }
        String device = trimToNull(environment.getDevice());
        String light = trimToNull(environment.getLight());
        String distance = trimToNull(environment.getDistance());
        if (device == null && light == null && distance == null) {
            return null;
        }
        TongueRecordCreateRequest.Environment normalized = new TongueRecordCreateRequest.Environment();
        normalized.setDevice(device);
        normalized.setLight(light);
        normalized.setDistance(distance);
        return jsonSupport.write(normalized);
    }

    private TongueRecordBriefVO toBriefVO(TongueRecord record) {
        TongueRecordBriefVO vo = new TongueRecordBriefVO();
        vo.setId(record.getId());
        vo.setStatus(record.getStatus());
        vo.setProgress(record.getProgress());
        vo.setCaptureTime(record.getCaptureTime());
        return vo;
    }

    private TongueRecordVO toVO(TongueRecord record, Long analysisId) {
        TongueRecordVO vo = new TongueRecordVO();
        vo.setId(record.getId());
        vo.setUserId(record.getUserId());
        vo.setHealthProfileId(record.getHealthProfileId());
        vo.setImageFileId(record.getImageFileId());
        vo.setSublingualFileId(record.getSublingualFileId());
        vo.setCaptureSource(record.getCaptureSource());
        vo.setCaptureTime(record.getCaptureTime());
        vo.setDeviceInfo(record.getDeviceInfo());
        vo.setEnvironment(jsonSupport.read(record.getEnvironmentJson(), TongueRecordVO.Environment.class));
        vo.setStatus(record.getStatus());
        vo.setProgress(record.getProgress());
        vo.setFailReasonCode(record.getFailReasonCode());
        vo.setFailReason(record.getFailReason());
        vo.setRetryCount(record.getRetryCount());
        vo.setAnalysisDurationMs(record.getAnalysisDurationMs());
        vo.setAnalysisId(analysisId);
        vo.setCreatedAt(record.getCreatedAt());
        return vo;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
