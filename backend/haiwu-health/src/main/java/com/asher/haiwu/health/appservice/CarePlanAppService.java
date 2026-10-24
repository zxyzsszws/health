package com.asher.haiwu.health.appservice;

import com.asher.haiwu.client.ShopClient;
import com.asher.haiwu.client.dto.CarePlanCreateRequest;
import com.asher.haiwu.client.dto.ProductBriefVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.health.entity.CarePlan;
import com.asher.haiwu.health.entity.HealthProfile;
import com.asher.haiwu.health.service.CarePlanService;
import com.asher.haiwu.health.support.HealthConstants;
import com.asher.haiwu.health.support.JsonSupport;
import com.asher.haiwu.health.support.ProfileResolver;
import com.asher.haiwu.health.support.RedisIdempotency;
import com.asher.haiwu.health.vo.CarePlanVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 调理方案：三个只读公开接口 + 一个内部生成接口（API接口文档.md §4.3.4 / §5.4）。
 *
 * <p><b>为什么生成必须在 health 侧写库</b>：{@code CARE_PLAN.active_uk} 是生成列
 * （{@code IF(status='active', health_profile_id, NULL)}）并带唯一键，同一档案至多一份 active。
 * 归档旧方案与插入新方案必须在**同一个事务**里，而事务边界只画在 owner 服务的 appservice
 * （路线 §1）——ai 服务只提交方案内容，不碰这两张表。
 *
 * <p><b>幂等</b>：{@code analysisId} 是键。Redis 里 {@code health:care-plan:analysis:{id}} →
 * {@code planId} 作为快路径，库里 {@code idx_source_analysis} 的查询作为兜底（Redis 被清空、
 * 重启丢键时仍能命中）——两者都命中不到才新建。命中时返回 {@code existing=true}，
 * **不新建、也不重复归档**。
 *
 * <p><b>商品实时字段</b>：{@code products[]} 的名称与价格由 {@code ShopClient.productBrief}
 * 补齐（§5.2 #5）。下架商品照样返回并置 {@code offShelf=true}（「失效项标注而非剔除」）；
 * shop 不可用时整个 {@code products} 仍返回，只是缺少实时字段——不因为一条 Feign 超时让
 * 方案页整页失败。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CarePlanAppService {

    private static final String IDEMPOTENCY_PREFIX = "health:care-plan:analysis:";

    private final CarePlanService carePlanService;
    private final ProfileResolver profileResolver;
    private final JsonSupport jsonSupport;
    private final RedisIdempotency redisIdempotency;
    private final ShopClient shopClient;

    /**
     * §4.3.4 当前生效方案；无则 {@code data: null}。
     *
     * <p>档案状态非 {@code active}（{@code merged}/{@code archived}）时一律 {@code null}
     * ——§4.3.1 的口径：「非 {@code active} 时其余读接口仍可用，但 {@code activePlan} 一律 {@code null}」。
     */
    public CarePlanVO active(Long userId) {
        HealthProfile profile = profileResolver.find(userId);
        if (profile == null || !HealthConstants.PROFILE_STATUS_ACTIVE.equals(profile.getStatus())) {
            return null;
        }
        CarePlan plan = carePlanService.getOne(Wrappers.<CarePlan>lambdaQuery()
            .eq(CarePlan::getHealthProfileId, profile.getId())
            .eq(CarePlan::getStatus, HealthConstants.CARE_PLAN_STATUS_ACTIVE)
            .orderByDesc(CarePlan::getId)
            .last("LIMIT 1"));
        return plan == null ? null : toVO(plan);
    }

    /** §4.3.4 历史方案（含 {@code archived}），排序 {@code created_at DESC, id DESC}。 */
    public PageResult<CarePlanVO> list(Long userId, int page, int pageSize) {
        HealthProfile profile = profileResolver.find(userId);
        if (profile == null) {
            return PageResult.of(0, page, pageSize, List.of());
        }
        Page<CarePlan> result = carePlanService.page(Page.of(page, pageSize),
            Wrappers.<CarePlan>lambdaQuery()
                .eq(CarePlan::getHealthProfileId, profile.getId())
                .orderByDesc(CarePlan::getCreatedAt)
                .orderByDesc(CarePlan::getId));

        List<CarePlanVO> records = new ArrayList<>(result.getRecords().size());
        for (CarePlan plan : result.getRecords()) {
            records.add(toVO(plan));
        }
        return PageResult.of(result.getTotal(), page, pageSize, records);
    }

    /** §4.3.4 详情；不存在或不属于当前用户 → {@code 404}（方案没有专属码）。 */
    public CarePlanVO detail(Long userId, Long id) {
        HealthProfile profile = profileResolver.require(userId);
        CarePlan plan = id == null ? null : carePlanService.getById(id);
        if (plan == null || !profile.getId().equals(plan.getHealthProfileId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "调理方案不存在");
        }
        return toVO(plan);
    }

    // ------------------------------------------------------------------ 内部生成

    /**
     * §5.4 #2 生成方案（{@code POST /internal/v1/health/care-plan}）。
     *
     * <p>步骤：幂等命中 → 校验 → 归档旧 active → 插入新 active → 写幂等键，全部在一个事务内。
     * 归档用 {@code UPDATE ... SET status='archived'} 而不是逐条改，且限定
     * {@code health_profile_id}，不会误伤别人的方案。
     */
    @Transactional
    public CarePlanCreateRequest.CarePlanBriefVO createFromAi(CarePlanCreateRequest request) {
        if (request == null || request.getProfileId() == null) {
            throw new BizException(ErrorCode.PROFILE_NOT_FOUND);
        }
        HealthProfile profile = profileResolver.requireById(request.getProfileId());

        String idempotencyKey = request.getAnalysisId() == null
            ? null
            : IDEMPOTENCY_PREFIX + request.getAnalysisId();
        CarePlan existing = findExisting(request, idempotencyKey);
        if (existing != null) {
            return brief(existing, true);
        }

        validate(request);
        archiveActive(profile.getId());

        CarePlan plan = new CarePlan();
        plan.setHealthProfileId(profile.getId());
        plan.setTitle(request.getTitle() == null || request.getTitle().isBlank()
            ? defaultTitle(request.getConstitutionType())
            : request.getTitle().trim());
        plan.setConstitutionType(request.getConstitutionType());
        plan.setSyndrome(trimToNull(request.getSyndrome()));
        plan.setSource(HealthConstants.CARE_PLAN_SOURCE_AI);
        plan.setSourceAnalysisId(request.getAnalysisId());
        plan.setStatus(HealthConstants.CARE_PLAN_STATUS_ACTIVE);
        plan.setValidFrom(LocalDate.now());
        plan.setSummary(trimToNull(request.getSummary()));
        plan.setAdviceJson(jsonSupport.write(normalizeAdvice(request.getAdviceGroups())));
        plan.setProductsJson(jsonSupport.write(request.getProducts() == null ? List.of() : request.getProducts()));

        try {
            carePlanService.save(plan);
        } catch (DuplicateKeyException e) {
            // 另一个并发请求已抢先插入 active 方案：uk_active_per_profile 兜住了重复
            throw new BizException(ErrorCode.CARE_PLAN_ACTIVE_CONFLICT);
        }
        if (idempotencyKey != null) {
            redisIdempotency.put(idempotencyKey, String.valueOf(plan.getId()), RedisIdempotency.DEFAULT_TTL);
        }
        return brief(plan, false);
    }

    /**
     * 幂等命中查询：先 Redis（快路径），再库内 {@code source_analysis_id}（兜底）。
     *
     * <p>两次查询都不命中才视为首次。Redis 里存的 {@code planId} 若已被删（极不可能，v1.5 无删方案
     * 的接口），继续走库内查询而不是当成「已存在」返回一个空对象。
     */
    private CarePlan findExisting(CarePlanCreateRequest request, String idempotencyKey) {
        if (idempotencyKey != null) {
            String planId = redisIdempotency.get(idempotencyKey);
            if (planId != null && !planId.isBlank()) {
                CarePlan cached = carePlanService.getById(Long.valueOf(planId));
                if (cached != null) {
                    return cached;
                }
            }
        }
        if (request.getAnalysisId() == null) {
            return null;
        }
        return carePlanService.getOne(Wrappers.<CarePlan>lambdaQuery()
            .eq(CarePlan::getSourceAnalysisId, request.getAnalysisId())
            .orderByDesc(CarePlan::getId)
            .last("LIMIT 1"));
    }

    private void archiveActive(Long profileId) {
        carePlanService.update(Wrappers.<CarePlan>lambdaUpdate()
            .eq(CarePlan::getHealthProfileId, profileId)
            .eq(CarePlan::getStatus, HealthConstants.CARE_PLAN_STATUS_ACTIVE)
            .set(CarePlan::getStatus, HealthConstants.CARE_PLAN_STATUS_ARCHIVED)
            .set(CarePlan::getValidTo, LocalDate.now()));
    }

    private static CarePlanCreateRequest.CarePlanBriefVO brief(CarePlan plan, boolean existing) {
        CarePlanCreateRequest.CarePlanBriefVO vo = new CarePlanCreateRequest.CarePlanBriefVO();
        vo.setPlanId(plan.getId());
        vo.setStatus(plan.getStatus());
        vo.setExisting(existing);
        return vo;
    }

    // ------------------------------------------------------------------ 校验

    /**
     * §4.3.4 校验：{@code groupCode} 白名单 → {@code 3302}；条目总数 ≤40 → {@code 3303}；
     * {@code constitutionType} 受九体质常量约束（无 CHECK，服务层白名单）。
     *
     * <p>{@code constitutionType} 越界报 {@code 400}——它是「参数格式错」，而 3302/3303 是方案内容
     * 层面的业务约束，两者语义不同，不合并。
     */
    private void validate(CarePlanCreateRequest request) {
        if (request.getConstitutionType() == null
            || !HealthConstants.CONSTITUTION_SET.contains(request.getConstitutionType().trim())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "constitutionType 不在九体质常量内");
        }
        List<CarePlanCreateRequest.AdviceGroup> groups = request.getAdviceGroups();
        if (groups == null || groups.isEmpty()) {
            throw new BizException(ErrorCode.CARE_PLAN_TOO_LARGE, "调理方案至少需要一组建议");
        }
        int entries = 0;
        for (CarePlanCreateRequest.AdviceGroup group : groups) {
            String code = group.getGroupCode() == null ? null : group.getGroupCode().trim();
            if (code == null || !HealthConstants.ADVICE_GROUP_CODES.contains(code)) {
                throw new BizException(ErrorCode.CARE_PLAN_GROUP_CODE_INVALID);
            }
            entries += group.getContent() == null ? 0 : group.getContent().size();
        }
        if (entries > HealthConstants.ADVICE_ENTRY_MAX) {
            throw new BizException(ErrorCode.CARE_PLAN_TOO_LARGE);
        }
    }

    /** 补齐 AI 未给的分组标题与图标，并统一 trim；顺序按调用方提交的顺序（不重排）。 */
    private static List<CarePlanVO.AdviceGroupVO> normalizeAdvice(
        List<CarePlanCreateRequest.AdviceGroup> groups) {
        List<CarePlanVO.AdviceGroupVO> result = new ArrayList<>(groups.size());
        for (CarePlanCreateRequest.AdviceGroup group : groups) {
            String code = group.getGroupCode().trim();
            CarePlanVO.AdviceGroupVO vo = new CarePlanVO.AdviceGroupVO();
            vo.setGroupCode(code);
            vo.setGroupTitle(isBlank(group.getGroupTitle())
                ? HealthConstants.ADVICE_GROUP_TITLES.getOrDefault(code, code)
                : group.getGroupTitle().trim());
            vo.setIcon(isBlank(group.getIcon())
                ? HealthConstants.ADVICE_GROUP_ICONS.getOrDefault(code, "sparkles")
                : group.getIcon().trim());
            vo.setContent(group.getContent() == null ? List.of() : group.getContent());
            vo.setEvidence(trimToNull(group.getEvidence()));
            result.add(vo);
        }
        return result;
    }

    private static String defaultTitle(String constitutionType) {
        return constitutionType + "调理方案";
    }

    // ------------------------------------------------------------------ 组装

    private CarePlanVO toVO(CarePlan plan) {
        CarePlanVO vo = new CarePlanVO();
        vo.setId(plan.getId());
        vo.setTitle(plan.getTitle());
        vo.setConstitutionType(plan.getConstitutionType());
        vo.setSyndrome(plan.getSyndrome());
        vo.setSource(plan.getSource());
        vo.setSourceAnalysisId(plan.getSourceAnalysisId());
        vo.setStatus(plan.getStatus());
        vo.setValidFrom(plan.getValidFrom());
        vo.setValidTo(plan.getValidTo());
        vo.setSummary(plan.getSummary());
        vo.setAdviceGroups(jsonSupport.readList(plan.getAdviceJson(), CarePlanVO.AdviceGroupVO.class));
        vo.setProducts(enrichProducts(jsonSupport.readList(plan.getProductsJson(),
            CarePlanVO.CarePlanProductVO.class)));
        vo.setCreatedAt(plan.getCreatedAt());
        return vo;
    }

    /**
     * 用 shop 的实时数据补齐 {@code name}/{@code price}/…（§5.2 #5）。
     *
     * <p>一次批量调用（{@code productIds} ≤50），不按商品循环调用。{@code skuIds} 只在全部商品都
     * 指定了 SKU 时才传——混合场景下 shop 侧对未指定 SKU 的商品会取最低价 SKU，这里按
     * {@code (productId, skuId)} 精确匹配，匹配不上的只补商品级字段。
     */
    private List<CarePlanVO.CarePlanProductVO> enrichProducts(List<CarePlanVO.CarePlanProductVO> products) {
        if (products.isEmpty()) {
            return products;
        }
        List<Long> productIds = products.stream()
            .map(CarePlanVO.CarePlanProductVO::getProductId)
            .filter(java.util.Objects::nonNull)
            .distinct()
            .toList();
        if (productIds.isEmpty()) {
            return products;
        }

        Map<String, ProductBriefVO> briefs;
        try {
            briefs = index(shopClient.productBrief(productIds, null).getData());
        } catch (RuntimeException e) {
            // shop 不可用：products 原样返回（只剩落库字段），不因为一条 Feign 超时让方案页失败
            log.warn("取商品摘要失败，方案商品缺少实时字段 planProducts={} err={}",
                productIds.size(), e.toString());
            return products;
        }

        for (CarePlanVO.CarePlanProductVO product : products) {
            ProductBriefVO brief = match(briefs, product.getProductId(), product.getSkuId());
            if (brief == null) {
                // 商品已被删除（shop 不返回不存在的 id）：保留落库字段，标注失效
                product.setOffShelf(true);
                continue;
            }
            product.setName(brief.getName());
            product.setSkuName(brief.getSkuName());
            product.setSpecText(brief.getSpecText());
            product.setPrice(brief.getPrice());
            product.setMarketPrice(brief.getMarketPrice());
            product.setMainImageFileId(brief.getMainImageFileId());
            product.setOffShelf(brief.getOffShelf());
        }
        return products;
    }

    private static Map<String, ProductBriefVO> index(List<ProductBriefVO> briefs) {
        Map<String, ProductBriefVO> map = new HashMap<>();
        if (briefs == null) {
            return map;
        }
        for (ProductBriefVO brief : briefs) {
            if (brief == null || brief.getProductId() == null) {
                continue;
            }
            // 同时登记「商品级」与「商品+SKU 级」两个键：前者给未指定 SKU 的项兜底
            map.putIfAbsent(key(brief.getProductId(), null), brief);
            if (brief.getSkuId() != null) {
                map.put(key(brief.getProductId(), brief.getSkuId()), brief);
            }
        }
        return map;
    }

    private static ProductBriefVO match(Map<String, ProductBriefVO> briefs, Long productId, Long skuId) {
        if (productId == null) {
            return null;
        }
        if (skuId != null) {
            ProductBriefVO exact = briefs.get(key(productId, skuId));
            if (exact != null) {
                return exact;
            }
        }
        return briefs.get(key(productId, null));
    }

    private static String key(Long productId, Long skuId) {
        return productId + ":" + (skuId == null ? "*" : skuId);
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
