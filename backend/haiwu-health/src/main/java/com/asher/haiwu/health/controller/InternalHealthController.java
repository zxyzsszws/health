package com.asher.haiwu.health.controller;

import com.asher.haiwu.client.dto.CarePlanCreateRequest;
import com.asher.haiwu.client.dto.ConstitutionWritebackRequest;
import com.asher.haiwu.client.dto.ConstitutionWritebackVO;
import com.asher.haiwu.client.dto.ProfileExistenceVO;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.health.appservice.CarePlanAppService;
import com.asher.haiwu.health.appservice.InternalHealthAppService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口（API接口文档.md §5.1 / §5.4 #2），实现 {@code HealthClient} 的三条路由。
 *
 * <p>四条约束（§5.1）：路径 {@code /internal/v1/**} 不带服务段、不经网关路由（网关只匹配
 * {@code /api/v1/**}）；{@code X-Internal-Token} 由 {@code InternalTokenFilter} 把守（缺失/不匹配
 * → HTTP 403 + {@code code 403}）；操作对象一律显式入参，**不读 {@code X-User-Id}**；
 * 写接口不重试（Feign 保持 {@code NEVER_RETRY}），幂等由 {@code analysisId} 承担。
 *
 * <p>不直接 {@code implements HealthClient}：Feign 接口上的 {@code @FeignClient} 注解会被
 * Spring MVC 连带解析（{@code name}/{@code contextId} 对控制器无意义），方法签名与路径逐一对齐即可，
 * 契约由 {@code HealthClient} 本身约束两端（与 {@code InternalUserController} 同一写法）。
 *
 * <p>本控制器**不标 {@code @RequiresPermission}**：权限拦截器本身跳过 {@code /internal/v1/**}
 * （内部接口的准入凭证是令牌，不是角色），标了反而会让人误以为角色也在参与判定。
 */
@RestController
@RequiredArgsConstructor
public class InternalHealthController {

    private final InternalHealthAppService internalHealthAppService;
    private final CarePlanAppService carePlanAppService;

    /** #2 把 {@code userId} 解析成 {@code health_profile_id}；无档案的用户不出现在返回列表里。 */
    @GetMapping("/internal/v1/health-profiles/existence")
    public ApiResponse<List<ProfileExistenceVO>> existence(@RequestParam("userIds") List<Long> userIds) {
        return ApiResponse.ok(internalHealthAppService.existence(userIds));
    }

    /** #2 体质判定回写；同 {@code analysisId} 重复回写结果不变（{@code changed=false}）。 */
    @PutMapping("/internal/v1/health-profiles/{profileId}/constitution")
    public ApiResponse<ConstitutionWritebackVO> writebackConstitution(@PathVariable("profileId") Long profileId,
        @RequestBody ConstitutionWritebackRequest request) {
        return ApiResponse.ok(internalHealthAppService.writebackConstitution(profileId, request));
    }

    /** #2 生成调理方案；同 {@code analysisId} 重复调用返回既有方案（{@code existing=true}）。 */
    @PostMapping("/internal/v1/health/care-plan")
    public ApiResponse<CarePlanCreateRequest.CarePlanBriefVO> createCarePlan(
        @RequestBody CarePlanCreateRequest request) {
        return ApiResponse.ok(carePlanAppService.createFromAi(request));
    }
}
