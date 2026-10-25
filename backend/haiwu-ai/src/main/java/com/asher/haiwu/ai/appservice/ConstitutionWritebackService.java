package com.asher.haiwu.ai.appservice;

import com.asher.haiwu.ai.entity.TongueRecord;
import com.asher.haiwu.ai.support.AiConstants;
import com.asher.haiwu.ai.support.QuestionnaireScoringSupport;
import com.asher.haiwu.client.HealthClient;
import com.asher.haiwu.client.dto.CarePlanCreateRequest;
import com.asher.haiwu.client.dto.ConstitutionWritebackRequest;
import io.seata.spring.annotation.GlobalTransactional;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * P5 · 体质回写与调理方案生成的全局事务边界（路线 §P5「把体质回写纳入
 * {@code @GlobalTransactional}」）。
 *
 * <p><b>为什么单独一个 bean</b>：{@code @GlobalTransactional} 靠代理生效，
 * 同类的 {@code this.xxx()} 自调用不穿代理，注解会静默失效——那比没有全局事务更糟，
 * 因为看起来像有。所以判定管线留在 {@code TongueAnalysisAppService}，
 * 两次跨库写搬进这个独立 bean。
 *
 * <p><b>全局事务包住的是哪两跳</b>：{@code ai → health} 的体质回写与调理方案生成，
 * 两者都落 {@code haiwu_health} 库，是两个分支。改之前的坏味道是「体质已改写但方案没生成」
 * 这种半状态（第二次 Feign 抖动时确实会出现）；现在第二条失败会连第一条一起按
 * {@code undo_log} 回滚，档案要么完整要么原样。
 *
 * <p><b>为什么异常在这里往上抛</b>：全局事务的回滚判定看的是「有没有异常穿过代理」。
 * 如果在 {@link #apply} 内部 catch 掉，TC 会以为两个分支都成功并提交，等于没有全局事务。
 * 所以降级决定（「回写失败不影响分析成功」的对外契约）留给调用方在代理之外做，
 * 见 {@code TongueAnalysisAppService#execute}。
 *
 * <p>幂等仍由 {@code analysisId} 承担（health 侧 {@code constitution:writeback:{analysisId}}
 * 幂等键），与全局事务无关：重放不会产生第二份方案。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConstitutionWritebackService {

    private final HealthClient healthClient;

    /**
     * 一次全局事务内完成体质回写 + 方案生成。
     *
     * <p>超时给 20s：本事务只有两次 Feign（各 3s read 上限）加 health 侧的本地写，
     * 比下单的 30s 更短，因为持有 health 库全局锁的时间越短越好——同一档案的并发写
     * 只有「用户连续跑两次分析」这一种来源。
     */
    @GlobalTransactional(name = "haiwu-ai-constitution-writeback", rollbackFor = Exception.class,
        timeoutMills = 20_000)
    public boolean apply(TongueRecord record, Long analysisId, QuestionnaireScoringSupport.Result result) {
        LocalDateTime now = LocalDateTime.now();
        ConstitutionWritebackRequest writeback = new ConstitutionWritebackRequest();
        writeback.setAnalysisId(String.valueOf(analysisId));
        writeback.setPrimaryConstitution(result.getPrimaryConstitution());
        writeback.setMainSyndrome(result.getSyndrome());
        writeback.setConstitutionSource(AiConstants.CONSTITUTION_SOURCE_QUESTIONNAIRE);
        writeback.setConstitutionAt(now);
        healthClient.writebackConstitution(record.getHealthProfileId(), writeback);
        healthClient.createCarePlan(buildCarePlan(record, analysisId, result));
        log.info("体质回写全局事务提交完成 analysisId={} profileId={}",
            analysisId, record.getHealthProfileId());
        return true;
    }

    /**
     * 组装方案请求。{@code groupTitle}/{@code icon} 刻意留空——health 侧
     * {@code CarePlanAppService.normalizeAdvice} 会按 {@code ADVICE_GROUP_CODES} 补默认中文名与图标，
     * ai 再写一份就成了两处定义，改一处必漏一处。
     *
     * <p>{@code products} 恒空数组：v1.5 没有「体质 → 商品」的选品数据源（§5.2 无 shop 搜索边）。
     */
    private CarePlanCreateRequest buildCarePlan(TongueRecord record, Long analysisId,
                                                QuestionnaireScoringSupport.Result result) {
        List<CarePlanCreateRequest.AdviceGroup> groups = new ArrayList<>();
        for (QuestionnaireScoringSupport.AdviceGroup group : result.adviceGroups()) {
            CarePlanCreateRequest.AdviceGroup target = new CarePlanCreateRequest.AdviceGroup();
            target.setGroupCode(group.getGroupCode());
            target.setContent(group.getContent());
            groups.add(target);
        }
        CarePlanCreateRequest request = new CarePlanCreateRequest();
        request.setProfileId(record.getHealthProfileId());
        request.setAnalysisId(analysisId);
        request.setTitle(result.getPrimaryConstitution() + "调理方案");
        request.setConstitutionType(result.getPrimaryConstitution());
        request.setSyndrome(result.getSyndrome());
        request.setSummary(result.summary());
        request.setAdviceGroups(groups);
        request.setProducts(List.of());
        return request;
    }
}
