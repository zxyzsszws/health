package com.asher.haiwu.user.service;

import java.util.List;

/**
 * 角色查询与默认角色授予（USER_ROLE ⋈ ROLE）。
 *
 * <p>独立于 MyBatis-Plus 生成的 {@link UserRoleService}：这里要的是跨表后的 role_code 列表，
 * 不是单表 CRUD。
 */
public interface RoleQueryService {

    /**
     * 用户的启用角色编码列表，用于 JWT 的 {@code roles} claim 与 {@code X-User-Roles} 头（§2.1/§2.2）。
     *
     * <p>无任何角色记录时兜底 {@code ["USER"]}——老数据（本模块上线前手工插入的用户）可能没建
     * USER_ROLE 行，鉴权链路不能因缺行而少一个角色。
     */
    List<String> roleCodesOf(Long userId);

    /** 新号授予默认 {@code USER} 角色；ROLE 表没有该编码的行时静默跳过（种子缺失属部署问题，不打断注册）。 */
    void grantDefaultRole(Long userId);
}
