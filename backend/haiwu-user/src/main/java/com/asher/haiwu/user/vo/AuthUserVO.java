package com.asher.haiwu.user.vo;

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
}
