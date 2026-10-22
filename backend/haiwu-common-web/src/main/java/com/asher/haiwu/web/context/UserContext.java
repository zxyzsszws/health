package com.asher.haiwu.web.context;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import java.util.List;

/**
 * 当前请求的用户上下文，数据来自网关注入的 {@code X-User-Id} 等请求头（§2.2）。
 *
 * <p>硬约束：下游服务**不解析 JWT**，只信任网关注入的头；业务接口取「当前用户」一律从这里，
 * **不接受请求体里的 userId**（越权防线）。头缺失即 {@code 401}，不把 {@code X-User-Id}
 * 当可选参数——所以这里用 {@link #requireUserId()} 而不是返回 null。
 *
 * <p>与 §9 第 6 项的差异（已登记）：那一项设想的是 {@code ThreadLocal} + 请求结束清理。
 * 这里改用 request scope 的 {@code RequestAttributes}，值随请求销毁，**结构上不可能泄漏到
 * 线程池的下一个请求**，比手工清理 ThreadLocal 更安全，用法不变。
 */
public final class UserContext {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_NICKNAME = "X-User-Nickname";
    public static final String HEADER_LEVEL_CODE = "X-User-Level-Code";
    public static final String HEADER_ROLES = "X-User-Roles";

    private static final String ROLE_SEPARATOR = ",";

    /** 未登录/未装配时的占位上下文：任何 {@code requireUserId()} 都会抛 401。 */
    public static final UserContext EMPTY = new UserContext(null, null, null, List.of());

    private final Long userId;
    private final String nickname;
    private final String levelCode;
    private final List<String> roles;

    private UserContext(Long userId, String nickname, String levelCode, List<String> roles) {
        this.userId = userId;
        this.nickname = nickname;
        this.levelCode = levelCode;
        this.roles = roles == null ? List.of() : List.copyOf(roles);
    }

    /** 由拦截器在请求进入时装配。 */
    public static UserContext of(Long userId, String nickname, String levelCode, List<String> roles) {
        return new UserContext(userId, nickname, levelCode, roles);
    }

    public static UserContext of(String rawUserId, String nickname, String levelCode, String rawRoles) {
        Long userId = parse(rawUserId);
        List<String> roles = rawRoles == null || rawRoles.isBlank()
            ? List.of()
            : List.of(rawRoles.split(ROLE_SEPARATOR));
        return new UserContext(userId, nickname, levelCode, roles);
    }

    private static Long parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /** 当前用户 ID；缺失或非法即 {@code 401}，调用方不必再判空。 */
    public Long requireUserId() {
        if (userId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return userId;
    }

    public Long getUserId() {
        return userId;
    }

    public String getNickname() {
        return nickname;
    }

    public String getLevelCode() {
        return levelCode;
    }

    public List<String> getRoles() {
        return roles;
    }
}