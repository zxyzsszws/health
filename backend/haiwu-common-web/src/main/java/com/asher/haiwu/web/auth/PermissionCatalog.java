package com.asher.haiwu.web.auth;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 角色 → 权限编码的**代码内静态表**（v1.5）。
 *
 * <p>为什么不是一张表：数据库设计 v1.5 §「只保留列、不建表」把 {@code ACCESS}/{@code ROLE_ACCESS}
 * 明确推迟到 v2，本期也没有任何授予接口（API接口文档.md §2.7「角色数据由运维直接写库，无授予接口」）。
 * 建表会得到一个**没有写入方**的空表，查询它等于每次都读空集。所以本期把「角色决定能做什么」
 * 这一层直接固化在代码里，接口层只认权限编码，v2 换成表驱动时**控制器不用改一行**。
 *
 * <p>没有 Redis 层：权限由 {@code X-User-Roles}（网关注入、源自 JWT {@code roles} claim）现算，
 * 不落任何缓存。多一层缓存只会让「角色已改、权限未生效」的窗口变长，而现算的成本是几次
 * {@code HashMap} 查找。
 *
 * <p>继承关系用「展开」表达而不是运行时递归：{@code EXPERT} 的集合里显式包含 {@code USER} 的全集，
 * 判定时只看一个角色自己的集合，避免循环引用与隐式放大。
 */
public final class PermissionCatalog {

    /** 超级管理员通配：{@link #grants} 见到它直接放行。 */
    public static final String WILDCARD = "*";

    public static final String ROLE_USER = "USER";
    public static final String ROLE_EXPERT = "EXPERT";
    public static final String ROLE_OPERATION = "OPERATION";
    public static final String ROLE_ADMIN = "ADMIN";

    /** 普通用户的基本能力：全部是「操作本人数据」，不含任何他人/后台数据。 */
    private static final List<String> USER_BASE = List.of(
        "user:profile:view",
        "user:profile:edit",
        "user:member-stats:view",
        "user:address:view",
        "user:address:create",
        "user:address:edit",
        "user:address:delete",
        "user:session:view",
        "user:session:revoke",
        "shop:cart:view",
        "shop:cart:edit",
        "shop:cart:delete",
        "shop:order:view",
        "shop:order:create",
        "shop:order:edit",
        "shop:payment:prepay",
        "shop:payment:view",
        "shop:payment:mock",
        // P3 健康域：全部是「本人档案」，没有医护/运营代管能力
        "health:profile:view",
        "health:profile:edit",
        "health:vital:view",
        "health:vital:edit",
        "health:report:view",
        "health:report:edit",
        "health:care-plan:view",
        // P3 AI 域：问卷判定与舌象记录；舌象图像识别本期未开通（8210），故无 upload 权限
        "ai:tongue:view",
        "ai:tongue:execute",
        "community:post:view-own",
        "community:post:create",
        "community:post:delete",
        "community:comment:create",
        "community:comment:delete",
        "community:comment:accept",
        "community:like:edit",
        "community:favorite:view",
        "community:favorite:edit");

    private static final Map<String, List<String>> ROLE_PERMISSIONS = Map.of(
        ROLE_USER, USER_BASE,
        // 入驻专家：普通用户能力 + 以 role='expert' 发布解答评论（§2.7，缺则 4105）
        ROLE_EXPERT, concat(USER_BASE, "community:comment:expert"),
        // 运营：普通用户能力 + 审核帖子（v1.5 无对应接口，为 v2 预留词汇）
        ROLE_OPERATION, concat(USER_BASE, "community:post:review"),
        ROLE_ADMIN, List.of(WILDCARD));

    private PermissionCatalog() {
    }

    /**
     * 角色集合能拿到的全部权限编码，按角色顺序去重。
     *
     * <p>返回给前端做菜单/按钮级降级（§2.6 {@code user.permissions}）；未知角色贡献空集，
     * 不抛错——角色编码是运维直接写库的自由文本，读到一个没见过的值不该让登录失败。
     */
    public static List<String> permissionsOf(Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return List.of();
        }
        Set<String> merged = new LinkedHashSet<>();
        for (String role : roles) {
            merged.addAll(ROLE_PERMISSIONS.getOrDefault(role, List.of()));
        }
        return List.copyOf(merged);
    }

    /** 角色集合是否覆盖 {@code permission}；空角色集合恒 {@code false}（fail-closed）。 */
    public static boolean grants(Collection<String> roles, String permission) {
        if (roles == null || roles.isEmpty() || permission == null) {
            return false;
        }
        for (String role : roles) {
            List<String> granted = ROLE_PERMISSIONS.get(role);
            if (granted == null) {
                continue;
            }
            if (granted.contains(WILDCARD) || granted.contains(permission)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> concat(List<String> base, String extra) {
        List<String> merged = new ArrayList<>(base);
        merged.add(extra);
        return List.copyOf(merged);
    }
}
