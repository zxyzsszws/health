package com.asher.haiwu.user.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户角色关联表（USER_ROLE）的**空壳**：§4.1「不登记」清单，任何方法都 404。
 *
 * <p>角色授予/回收属运营后台能力，v1.5 未开通；读侧（JWT 的 roles claim）由
 * {@code RoleQueryService} 承担，不需要对外 CRUD。
 */
@RestController
@RequestMapping("/api/v1/user/user-role")
public class UserRoleController {
}
