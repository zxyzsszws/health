package com.asher.haiwu.client;

import com.asher.haiwu.client.dto.CarePlanCreateRequest;
import com.asher.haiwu.client.dto.ConstitutionWritebackRequest;
import com.asher.haiwu.client.dto.ConstitutionWritebackVO;
import com.asher.haiwu.client.dto.ProfileExistenceVO;
import com.asher.haiwu.common.api.ApiResponse;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 健康档案存在性校验、体质判定结果回写与调理方案生成（API接口文档.md §5.4 #2）。
 *
 * <p>调用方只有 {@code haiwu-ai}，全部走 {@code /internal/v1/**}：路径不带服务段、不经网关、
 * 必带 {@code X-Internal-Token}（§5.1），且**不读 {@code X-User-Id}**——操作对象一律显式传
 * {@code userId}/{@code profileId}。
 *
 * <p>三条幂等/归属口径：
 * <ul>
 *   <li>{@code writebackConstitution} 的幂等键是 {@code analysisId}：同一分析重复回写返回
 *       {@code changed=false}，且**不覆盖**已有结论（先到者为准，避免两次分析互相打架）。</li>
 *   <li>{@code profileId} 与 {@code analysisId} 归属不一致 → {@code 3001}。v1.5 没有
 *       「分析属于哪个档案」的外键方向保证，ai 侧须在调用前自查
 *       {@code TONGUE_ANALYSIS.tongue_record_id → TONGUE_RECORD.health_profile_id}。</li>
 *   <li>{@code createCarePlan} 同 {@code analysisId} 重复调用返回既有方案（{@code existing=true}），
 *       不新建、也不重复归档。</li>
 * </ul>
 */
@FeignClient(name = "haiwu-health", contextId = "healthClient")
public interface HealthClient {

    /**
     * #2 AI 提交前置校验：把 {@code userId} 解析成 {@code health_profile_id}。
     *
     * <p>无档案的 userId 不出现在返回列表里（不是 {@code null} 元素）。{@code userIds} ≤50 个。
     */
    @GetMapping("/internal/v1/health-profiles/existence")
    ApiResponse<List<ProfileExistenceVO>> profileExistence(@RequestParam("userIds") List<Long> userIds);

    /** #2 体质判定回写；同 {@code analysisId} 重复回写结果不变。 */
    @PutMapping("/internal/v1/health-profiles/{profileId}/constitution")
    ApiResponse<ConstitutionWritebackVO> writebackConstitution(@PathVariable("profileId") Long profileId,
                                                               @RequestBody ConstitutionWritebackRequest request);

    /**
     * #2 生成调理方案（§4.3.4 的副作用）。
     *
     * <p>**必须由 health 侧写库**而不是 ai 直连：{@code uk_active_per_profile} 要求同一档案至多一份
     * active 方案，归档旧方案与插入新方案必须在同一事务里，而事务边界只画在 owner 服务的
     * {@code appservice}（路线 §1）。ai 只提交方案内容。
     */
    @PostMapping("/internal/v1/health/care-plan")
    ApiResponse<CarePlanCreateRequest.CarePlanBriefVO> createCarePlan(@RequestBody CarePlanCreateRequest request);
}
