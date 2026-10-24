package com.asher.haiwu.user.vo;

import java.util.List;
import lombok.Data;

/**
 * 登录响应与 {@code GET /auth/me} 共用的用户概要（§2.6）。
 *
 * <p>两处「同形」：{@code /auth/me} = 登录响应的 {@code user} + {@code loggedIn: true}；
 * 登录响应的 {@code user} 带 {@code newAccount}（首登建号标记，前端据此引导建档）。
 * 两个标记字段都保留在本 VO 里，各接口按契约填值——未赋值的 {@code loggedIn} 为 null，
 * {@code /auth/me} 必须显式置 {@code true}。
 */
@Data
public class AuthUserVO {

    private Long id;
    private Long avatarFileId;
    private String avatarUrl;
    private String nickname;
    /** 脱敏展示位（§1.10） */
    private String phone;
    private String levelCode;
    /** 中文，阈值现算 */
    private String levelName;
    private Integer points;
    private Integer growthValue;
    /** true = 本次为验证码首登建号（R11：首登即注册） */
    private Boolean newAccount;
    /** 仅 /auth/me 返回 true（前端 store 字段名，由接口而非硬编码提供） */
    private Boolean loggedIn;

    /**
     * 启用角色编码（{@code USER}/{@code EXPERT}/{@code OPERATION}/{@code ADMIN}），§2.6。
     *
     * <p>与 JWT {@code roles} claim 同源，前端路由 {@code meta.roles} 与菜单过滤据此判定。
     * 放在响应里而不是让前端解 JWT：解 JWT 需要密钥，而前端拿不到也不该拿。
     */
    private List<String> roles;

    /**
     * 角色展开后的权限编码，只读展示用（菜单/按钮置灰）。
     *
     * <p><b>不是安全边界</b>——真正的拦截在下游 {@code @RequiresPermission}，这里给前端是为了
     * 不渲染注定 403 的入口（§1.3 降级表现）。改了角色表就得重新登录/刷新 {@code me} 才会更新。
     */
    private List<String> permissions;
}
