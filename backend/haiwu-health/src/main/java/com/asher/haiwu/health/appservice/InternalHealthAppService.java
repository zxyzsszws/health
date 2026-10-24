package com.asher.haiwu.health.appservice;

import com.asher.haiwu.client.dto.ConstitutionWritebackRequest;
import com.asher.haiwu.client.dto.ConstitutionWritebackVO;
import com.asher.haiwu.client.dto.ProfileExistenceVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.health.entity.HealthProfile;
import com.asher.haiwu.health.service.HealthProfileService;
import com.asher.haiwu.health.support.HealthConstants;
import com.asher.haiwu.health.support.ProfileResolver;
import com.asher.haiwu.health.support.RedisIdempotency;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 健康域的内部接口（API接口文档.md §5.1 / §5.4 #2）：档案存在性查询与体质判定回写。
 *
 * <p>调用方只有 {@code haiwu-ai}。三条贯穿全类的口径：
 * <ul>
 *   <li><b>不读 {@code X-User-Id}</b>：操作对象一律是显式入参，网关注入的头在这条链路上没有语义
 *       （内部接口不经网关）。</li>
 *   <li><b>{@code X-Internal-Token} 由 {@code InternalTokenFilter} 把守</b>，本类不重复校验——
 *       过滤器在请求进入控制器之前就已拒绝，控制器里再判一次只会让两条规则有机会不一致。</li>
 *   <li><b>幂等键 {@code analysisId}</b>：同一分析重复回写返回 {@code changed=false} 且
 *       **不覆盖**已有结论（先到者为准，避免两次分析互相打架）。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InternalHealthAppService {

    private static final String CONSTITUTION_IDEMPOTENCY_PREFIX = "health:constitution:analysis:";

    /** 单次存在性查询的 id 上限（§5.4：≤50 个）。 */
    private static final int EXISTENCE_MAX = 50;

    /** {@code constitution_source} 白名单（§5.4）。 */
    private static final List<String> CONSTITUTION_SOURCES = List.of("tongue", "questionnaire", "doctor");

    private final HealthProfileService healthProfileService;
    private final ProfileResolver profileResolver;
    private final RedisIdempotency redisIdempotency;

    /**
     * §5.4 档案存在性：把 {@code userId} 解析成 {@code health_profile_id}。
     *
     * <p>**只返回有档案的用户**——无档案的 userId 不出现在列表里（调用方据此判空，
     * 不要靠 {@code null} 元素）。
     */
    public List<ProfileExistenceVO> existence(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        List<Long> distinct = userIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinct.size() > EXISTENCE_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                "userIds 最多 " + EXISTENCE_MAX + " 个");
        }
        List<HealthProfile> profiles = healthProfileService.list(Wrappers.<HealthProfile>lambdaQuery()
            .in(HealthProfile::getUserId, distinct));

        List<ProfileExistenceVO> result = new ArrayList<>(profiles.size());
        for (HealthProfile profile : profiles) {
            ProfileExistenceVO vo = new ProfileExistenceVO();
            vo.setUserId(profile.getUserId());
            vo.setProfileId(profile.getId());
            vo.setStatus(profile.getStatus());
            result.add(vo);
        }
        return result;
    }

    /**
     * §5.4 体质判定回写。
     *
     * <p>执行顺序（顺序本身就是归属校验）：
     * <ol>
     *   <li>幂等键已存在 → 直接返回既有值（{@code changed=false}），**不校验也不覆盖**。
     *       重复投递不该因为第二次的入参不同而报错，那会让「重试」变成「失败」。</li>
     *   <li>{@code profileId} 不存在 → {@code 3001}。</li>
     *   <li>幂等键此前指向**另一个** {@code profileId} → {@code 3001}（归属不一致）。</li>
     *   <li>写入，并在事务提交后落幂等键。</li>
     * </ol>
     *
     * <p>⚠ v1.5 没有「一个分析属于一个档案」的外键方向保证，
     * {@code TONGUE_ANALYSIS.tongue_record_id → TONGUE_RECORD.health_profile_id} 由 ai 侧在调用前
     * 自查；health 侧只能校验「同一个 analysisId 没有被回写到两个档案」这件可观测的事。
     */
    @Transactional
    public ConstitutionWritebackVO writebackConstitution(Long profileId, ConstitutionWritebackRequest request) {
        if (request == null || isBlank(request.getAnalysisId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "analysisId 必填");
        }
        String analysisId = request.getAnalysisId().trim();
        String key = CONSTITUTION_IDEMPOTENCY_PREFIX + analysisId;

        String boundProfileId = redisIdempotency.get(key);
        if (boundProfileId != null && !boundProfileId.isBlank()) {
            HealthProfile bound = healthProfileService.getById(Long.valueOf(boundProfileId));
            if (bound == null) {
                throw new BizException(ErrorCode.PROFILE_NOT_FOUND);
            }
            if (!bound.getId().equals(profileId)) {
                // 同一分析被回写到另一个档案：归属不一致
                throw new BizException(ErrorCode.PROFILE_NOT_FOUND);
            }
            log.info("体质回写命中幂等键，返回既有值 analysisId={} profileId={}", analysisId, profileId);
            return toVO(bound, analysisId, false);
        }

        HealthProfile profile = profileResolver.requireById(profileId);
        validate(request);

        String constitutionSource = isBlank(request.getConstitutionSource())
            ? "questionnaire"
            : request.getConstitutionSource().trim();
        LocalDateTime constitutionAt = request.getConstitutionAt() == null
            ? LocalDateTime.now()
            : request.getConstitutionAt();

        healthProfileService.update(Wrappers.<HealthProfile>lambdaUpdate()
            .eq(HealthProfile::getId, profileId)
            .set(HealthProfile::getMainConstitution, request.getPrimaryConstitution().trim())
            .set(HealthProfile::getMainSyndrome, trimToNull(request.getMainSyndrome()))
            .set(HealthProfile::getConstitutionSource, constitutionSource)
            .set(HealthProfile::getConstitutionAt, constitutionAt));

        // 幂等键在写库之后落：先落键再写库会让「写库失败但键已占位」的请求永久返回旧值
        redisIdempotency.put(key, String.valueOf(profileId), RedisIdempotency.DEFAULT_TTL);

        HealthProfile refreshed = healthProfileService.getById(profileId);
        return toVO(refreshed == null ? profile : refreshed, analysisId, true);
    }

    // ------------------------------------------------------------------ 组装

    private static ConstitutionWritebackVO toVO(HealthProfile profile, String analysisId, boolean changed) {
        ConstitutionWritebackVO vo = new ConstitutionWritebackVO();
        vo.setProfileId(profile.getId());
        vo.setAnalysisId(analysisId);
        vo.setPrimaryConstitution(profile.getMainConstitution());
        vo.setMainSyndrome(profile.getMainSyndrome());
        vo.setConstitutionSource(profile.getConstitutionSource());
        vo.setConstitutionAt(profile.getConstitutionAt());
        vo.setChanged(changed);
        return vo;
    }

    // ------------------------------------------------------------------ 校验

    /** {@code primaryConstitution} 不在九常量内 → {@code 400}；{@code mainSyndrome} >64 字 → {@code 400}。 */
    private static void validate(ConstitutionWritebackRequest request) {
        String constitution = request.getPrimaryConstitution();
        if (isBlank(constitution) || !HealthConstants.CONSTITUTION_SET.contains(constitution.trim())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "primaryConstitution 不在九体质常量内");
        }
        if (!isBlank(request.getMainSyndrome()) && request.getMainSyndrome().trim().length() > 64) {
            throw new BizException(ErrorCode.BAD_REQUEST, "mainSyndrome 最多 64 字");
        }
        if (!isBlank(request.getConstitutionSource())
            && !CONSTITUTION_SOURCES.contains(request.getConstitutionSource().trim())) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                "constitutionSource 只能为 tongue/questionnaire/doctor");
        }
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
