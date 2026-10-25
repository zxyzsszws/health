package com.asher.haiwu.ai.appservice;

import com.asher.haiwu.ai.dto.AnalysisExecuteRequest;
import com.asher.haiwu.ai.entity.TongueAnalysis;
import com.asher.haiwu.ai.entity.TongueRecord;
import com.asher.haiwu.ai.mapper.TongueAnalysisMapper;
import com.asher.haiwu.ai.service.TongueAnalysisService;
import com.asher.haiwu.ai.service.TongueRecordService;
import com.asher.haiwu.ai.support.AiConstants;
import com.asher.haiwu.ai.support.JsonSupport;
import com.asher.haiwu.ai.support.QuestionnaireScale;
import com.asher.haiwu.ai.support.QuestionnaireScoringSupport;
import com.asher.haiwu.ai.vo.AnalysisExecuteVO;
import com.asher.haiwu.ai.vo.TongueAnalysisVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 问卷判定：执行、最新、按 ID、按记录（API接口文档.md §4.4.2）。
 *
 * <p><b>契约按异步、实现按同步</b>：文档把 {@code execute} 定义为「立即返回 {@code analyzing/25}，
 * 客户端轮询」。本工程后端没有任何异步基建（全仓无 {@code @EnableAsync}/{@code @Async}/
 * {@code TaskExecutor}），判定本身是 9 个答案的纯算术（微秒级），因此整条管线在请求内跑完并落库，
 * 但**响应仍按契约返回受理态快照**。客户端第一次轮询就看到 {@code analyzed}；50/75 两个中间态
 * 不会被观测到，前端的 4 步进度由它自己的计时器推进（{@code TONGUE_RECORD.progress} 的 DB 注释
 * 原文即「analyzing 为异步队列与前端 4 步进度预留」）。这样既不发明一套线程池，也不让调用方
 * 等一个假的进度——P5 引入真正的异步队列时，只需把管线搬到消费者里，对外契约一字不改。
 *
 * <p><b>事务边界</b>（P5 换轨，路线 §P5「把体质回写纳入 {@code @GlobalTransactional}」）：
 * 本地写库（插 {@code TONGUE_ANALYSIS} + 更新 {@code TONGUE_RECORD}）仍包在
 * {@link TransactionTemplate} 里；两次跨库写（体质回写、方案生成）搬进
 * {@link ConstitutionWritebackService} 的全局事务——它们同落 {@code haiwu_health} 库，
 * 第二条失败会连第一条一起按 {@code undo_log} 回滚。
 *
 * <p>降级契约不变：回写失败只记日志不抛，分析结果照样可读。但顺序是「异常先穿过 Seata
 * 代理触发回滚，再由本类在代理之外 catch」——在 {@code apply} 内部吞掉异常会让 TC 以为
 * 成功并提交两个分支，等于没有全局事务。
 *
 * <p>这里仍然不用方法级 {@code @Transactional} 包整条管线：判定的本地写与两次跨库写
 * 不是一个原子单位（判定已经成功，回写属于附带更新），把它们圈进同一个本地事务只会让
 * 长事务持有 DB 连接去等网络。
 *
 * <p><b>幂等由状态机承担</b>：{@code analyzing} 中重复提交 → {@code 5005}（返回当前进度，不重跑）；
 * {@code analyzed} 后重复提交 → {@code 5002}；{@code uk_tongue_record} 保证一个记录至多一份结果。
 * 即便并发穿过状态检查，第二次插入会撞唯一键，最终仍是一份结果。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TongueAnalysisAppService {

    private final TongueAnalysisService tongueAnalysisService;
    private final TongueRecordService tongueRecordService;
    private final TongueAnalysisMapper tongueAnalysisMapper;
    private final ConstitutionWritebackService writebackService;
    private final JsonSupport jsonSupport;
    private final TransactionTemplate transactionTemplate;

    /**
     * §4.4.2 提交问卷并触发判定。
     *
     * <p>执行顺序即错误优先级：归属（{@code 5001}）→ 状态机（{@code 5005}/{@code 5002}）→
     * 量表版本（{@code 5004}）→ 答案完整性（{@code 400}）。归属最先，避免用别人的 {@code recordId}
     * 探测状态与版本。
     */
    public AnalysisExecuteVO execute(Long userId, AnalysisExecuteRequest request) {
        TongueRecord record = requireOwned(userId, request.getRecordId());
        requireExecutable(record);

        if (!QuestionnaireScale.VERSION.equals(request.getQuestionnaireVersion())) {
            throw new BizException(ErrorCode.QUESTIONNAIRE_VERSION_STALE);
        }
        Map<String, Integer> answers = validateAnswers(request.getAnswers());

        // 受理态先落库：并发的第二次提交立刻命中 5005，而不是两份结果
        markAnalyzing(record);

        long startedAt = System.nanoTime();
        QuestionnaireScoringSupport.Result result = QuestionnaireScoringSupport.score(answers);
        long durationMs = (System.nanoTime() - startedAt) / 1_000_000;

        Long analysisId;
        try {
            analysisId = transactionTemplate.execute(status ->
                persist(record, result, answers, durationMs));
        } catch (RuntimeException e) {
            log.error("问卷判定落库失败，标记为 engine_error recordId={}", record.getId(), e);
            markFailed(record, e);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "分析失败，请稍后重试");
        }
        if (analysisId == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "分析失败，请稍后重试");
        }

        // P5：两次跨库写改由独立 bean 的全局事务承担（同类自调用会让 @GlobalTransactional
        // 代理失效，所以不能留在这里）。降级契约不变：判定结果已在 ai 库提交，回写失败
        // 只记日志不抛，报告页照样能打开——但此刻 health 侧的两个分支已被 TC 一起回滚，
        // 不会再留下「体质改写了、方案没生成」的半状态。
        try {
            writebackService.apply(record, analysisId, result);
        } catch (RuntimeException e) {
            log.warn("体质回写全局事务已回滚 analysisId={} profileId={} err={}",
                analysisId, record.getHealthProfileId(), e.toString());
        }
        return analyzingSnapshot(record.getId());
    }

    /** §4.4.2 最新一次分析；没有结果时 {@code data:null}（报告页首屏走空态）。 */
    public TongueAnalysisVO latest(Long userId) {
        TongueAnalysis analysis = tongueAnalysisMapper.selectLatestByUser(userId);
        return analysis == null ? null : toVO(analysis);
    }

    /** §4.4.2 指定分析（{@code /ai/report/:id}）；非本人与不存在统一 {@code 5001}。 */
    public TongueAnalysisVO detail(Long userId, Long id) {
        TongueAnalysis analysis = id == null ? null : tongueAnalysisService.getById(id);
        if (analysis == null) {
            throw new BizException(ErrorCode.ANALYSIS_NOT_FOUND);
        }
        requireOwned(userId, analysis.getTongueRecordId());
        return toVO(analysis);
    }

    /** §4.4.2 按记录查；该记录尚未判定时 {@code data:null}（轮询中途，正常状态）。 */
    public TongueAnalysisVO byRecordId(Long userId, Long recordId) {
        TongueRecord record = requireOwned(userId, recordId);
        TongueAnalysis analysis = tongueAnalysisService.getOne(Wrappers.<TongueAnalysis>lambdaQuery()
            .eq(TongueAnalysis::getTongueRecordId, record.getId())
            .last("LIMIT 1"));
        return analysis == null ? null : toVO(analysis);
    }

    // ------------------------------------------------------------------ 状态机

    /** 取自己的记录；不存在或不属于当前用户都报 {@code 5001}（不泄露他人数据存在性）。 */
    private TongueRecord requireOwned(Long userId, Long recordId) {
        TongueRecord record = recordId == null ? null : tongueRecordService.getById(recordId);
        if (record == null || !userId.equals(record.getUserId())) {
            throw new BizException(ErrorCode.ANALYSIS_NOT_FOUND);
        }
        return record;
    }

    /**
     * 只有 {@code pending} 与「{@code failed} 且未达重试上限」可执行。
     *
     * <p>{@code 5003} 是文档**刻意不分配**的码（「由 {@code 5002}/{@code 5005} 组合表达，
     * 避免无触发路径的死码」），所以重试上限命中 {@code 5002} 而不是新码。
     */
    private void requireExecutable(TongueRecord record) {
        String status = record.getStatus();
        if (AiConstants.STATUS_ANALYZING.equals(status)) {
            throw new BizException(ErrorCode.ANALYSIS_IN_PROGRESS, ErrorCode.ANALYSIS_IN_PROGRESS.getMessage(),
                Map.of("progress", record.getProgress() == null
                    ? AiConstants.PROGRESS_ACCEPTED : record.getProgress()));
        }
        if (AiConstants.STATUS_ANALYZED.equals(status)) {
            throw new BizException(ErrorCode.ANALYSIS_ALREADY_DONE);
        }
        if (AiConstants.STATUS_FAILED.equals(status)) {
            int retryCount = record.getRetryCount() == null ? 0 : record.getRetryCount();
            if (retryCount >= AiConstants.MAX_RETRY) {
                throw new BizException(ErrorCode.ANALYSIS_ALREADY_DONE,
                    "该记录重试次数已达上限（" + AiConstants.MAX_RETRY + "）");
            }
            return;
        }
        if (!AiConstants.STATUS_PENDING.equals(status)) {
            // 状态列有 CHECK，走到这里说明数据被外部改坏；按「不可执行」处理，不猜一个状态
            throw new BizException(ErrorCode.CONFLICT, "当前记录状态不允许分析");
        }
    }

    /**
     * 答案校验：覆盖量表全部题目、分值在 {@code scale.min..max}、无未知题号。
     *
     * <p>重复提交同一 {@code code} 以最后一次为准（前端重填后整表提交是常态）。
     * 缺题与越界都报 {@code 400} 并点名题号——「参数错误」这种笼统文案对填表页没有帮助。
     */
    private Map<String, Integer> validateAnswers(List<AnalysisExecuteRequest.Answer> answers) {
        Map<String, Integer> collected = new LinkedHashMap<>();
        for (AnalysisExecuteRequest.Answer answer : answers) {
            String code = answer.getCode() == null ? null : answer.getCode().trim();
            if (code == null || !QuestionnaireScale.BY_CODE.containsKey(code)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "未知题目编码：" + answer.getCode());
            }
            Integer score = answer.getScore();
            if (score == null || score < QuestionnaireScale.MIN_SCORE || score > QuestionnaireScale.MAX_SCORE) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                    "题目 " + code + " 的得分需在 " + QuestionnaireScale.MIN_SCORE
                        + "–" + QuestionnaireScale.MAX_SCORE + " 之间");
            }
            collected.put(code, score);
        }
        List<String> missing = new ArrayList<>();
        for (QuestionnaireScale.Item item : QuestionnaireScale.ITEMS) {
            if (!collected.containsKey(item.getCode())) {
                missing.add(item.getCode());
            }
        }
        if (!missing.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "问卷未答完，缺少题目：" + String.join(",", missing));
        }
        return collected;
    }

    /** 受理态：{@code analyzing} + 25；{@code failed} 重跑时复用同一行并 {@code retry_count + 1}。 */
    private void markAnalyzing(TongueRecord record) {
        boolean retry = AiConstants.STATUS_FAILED.equals(record.getStatus());
        tongueRecordService.lambdaUpdate()
            .eq(TongueRecord::getId, record.getId())
            .set(TongueRecord::getStatus, AiConstants.STATUS_ANALYZING)
            .set(TongueRecord::getProgress, AiConstants.PROGRESS_ACCEPTED)
            .set(TongueRecord::getFailReasonCode, null)
            .set(TongueRecord::getFailReason, null)
            .set(retry, TongueRecord::getRetryCount, retry
                ? (record.getRetryCount() == null ? 0 : record.getRetryCount()) + 1
                : record.getRetryCount())
            .update();
    }

    /**
     * 本地事务体：清掉该记录的旧结果 → 插分析结果 → 记录置 {@code analyzed/100}。
     *
     * <p><b>先删旧结果</b>：{@code failed} 重试复用同一 {@code TONGUE_RECORD} 行（DB 注释原文
     * 「failed 重试复用同一行并 retry_count + 1，不新增记录」），而 {@code uk_tongue_record} 保证
     * 1:1。若上一次尝试已插过 {@code TONGUE_ANALYSIS}（例如插成功但状态更新失败，或被外部置为
     * {@code failed}），直接再插会撞唯一键、整次重试报 500。重试的语义是「覆盖上一次的结论」，
     * 所以删旧插新，而不是留着旧结果再插一条。
     *
     * <p>顺序是「先插结果再改状态」：反过来会有一瞬间「记录已 analyzed 但报告读不到」，
     * 轮询的客户端正好落进这个窗口就会看到空报告。
     */
    private Long persist(TongueRecord record, QuestionnaireScoringSupport.Result result,
                         Map<String, Integer> answers, long durationMs) {
        tongueAnalysisService.remove(Wrappers.<TongueAnalysis>lambdaQuery()
            .eq(TongueAnalysis::getTongueRecordId, record.getId()));

        TongueAnalysis analysis = new TongueAnalysis();
        analysis.setTongueRecordId(record.getId());
        analysis.setPrimaryConstitution(result.getPrimaryConstitution());
        analysis.setSecondaryConstitution(result.getSecondaryConstitution());
        analysis.setConstitutionScores(jsonSupport.write(result.getScores()));
        // 六个中文特征列 v1.5 无生产者，全部保持 null（§4.4.2 硬约束）
        analysis.setFeatureJson(null);
        analysis.setCauseAnalysis(jsonSupport.write(result.getCauses()));
        analysis.setSyndrome(result.getSyndrome());
        // 自评问卷不存在「判定置信度」这一测量量：保持 null，前端隐藏置信度区块
        analysis.setConfidence(null);
        analysis.setSummary(result.summary());
        analysis.setSuggestion(result.suggestion());
        analysis.setEngineCode(AiConstants.ENGINE_CODE_QUESTIONNAIRE);
        analysis.setEngineVersion(QuestionnaireScale.VERSION);
        analysis.setRawResult(jsonSupport.write(Map.of(
            "questionnaireVersion", QuestionnaireScale.VERSION,
            "answers", answers)));
        analysis.setAnalyzedAt(LocalDateTime.now());
        tongueAnalysisService.save(analysis);

        tongueRecordService.lambdaUpdate()
            .eq(TongueRecord::getId, record.getId())
            .set(TongueRecord::getStatus, AiConstants.STATUS_ANALYZED)
            .set(TongueRecord::getProgress, AiConstants.PROGRESS_DONE)
            .set(TongueRecord::getFailReasonCode, null)
            .set(TongueRecord::getFailReason, null)
            .set(TongueRecord::getAnalysisDurationMs, (int) Math.min(durationMs, Integer.MAX_VALUE))
            .update();
        return analysis.getId();
    }

    /** 判定管线自身出错：记录置 {@code failed} + {@code engine_error}（v1.5 仅有的两种失败码之一）。 */
    private void markFailed(TongueRecord record, RuntimeException cause) {
        try {
            tongueRecordService.lambdaUpdate()
                .eq(TongueRecord::getId, record.getId())
                .set(TongueRecord::getStatus, AiConstants.STATUS_FAILED)
                .set(TongueRecord::getFailReasonCode, AiConstants.FAIL_ENGINE_ERROR)
                .set(TongueRecord::getFailReason, truncate(cause.getMessage()))
                .update();
        } catch (RuntimeException e) {
            // 标记失败本身也失败：只记日志，原始异常仍向上抛——不能用一个次生异常盖掉主因
            log.error("标记判定失败状态时出错 recordId={}", record.getId(), e);
        }
    }

    private AnalysisExecuteVO analyzingSnapshot(Long recordId) {
        AnalysisExecuteVO vo = new AnalysisExecuteVO();
        vo.setRecordId(recordId);
        vo.setStatus(AiConstants.STATUS_ANALYZING);
        vo.setProgress(AiConstants.PROGRESS_ACCEPTED);
        vo.setPollAfterMs(AiConstants.POLL_AFTER_MS);
        return vo;
    }

    // ------------------------------------------------------------------ 转换

    private TongueAnalysisVO toVO(TongueAnalysis analysis) {
        TongueAnalysisVO vo = new TongueAnalysisVO();
        vo.setId(analysis.getId());
        vo.setTongueRecordId(analysis.getTongueRecordId());
        vo.setPrimaryConstitution(analysis.getPrimaryConstitution());
        vo.setSecondaryConstitution(analysis.getSecondaryConstitution());
        vo.setConstitutionScores(jsonSupport.readList(analysis.getConstitutionScores(),
            TongueAnalysisVO.ConstitutionScoreVO.class));
        vo.setTongueColor(analysis.getTongueColor());
        vo.setTongueShape(analysis.getTongueShape());
        vo.setCoatingColor(analysis.getCoatingColor());
        vo.setCoatingThickness(analysis.getCoatingThickness());
        vo.setToothMark(analysis.getToothMark());
        vo.setSublingualVein(analysis.getSublingualVein());
        vo.setFeatures(jsonSupport.readList(analysis.getFeatureJson(), String.class));
        vo.setCauses(jsonSupport.readList(analysis.getCauseAnalysis(), TongueAnalysisVO.CauseVO.class));
        vo.setSyndrome(analysis.getSyndrome());
        vo.setConfidence(analysis.getConfidence());
        vo.setSummary(analysis.getSummary());
        vo.setSuggestion(analysis.getSuggestion());
        vo.setEngineCode(analysis.getEngineCode());
        vo.setEngineVersion(analysis.getEngineVersion());
        vo.setAnalyzedAt(analysis.getAnalyzedAt());
        return vo;
    }

    private static String truncate(String value) {
        if (value == null) {
            return "判定管线异常";
        }
        return value.length() <= AiConstants.FAIL_REASON_MAX_LENGTH
            ? value
            : value.substring(0, AiConstants.FAIL_REASON_MAX_LENGTH);
    }
}
