package com.asher.haiwu.user.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 角色表（ROLE）的**空壳**：API接口文档.md §4.1 把 {@code /api/v1/user/role} 列在「不登记」清单里，
 * v1.5 没有任何后台接口（角色授予走 SQL），所以这里刻意不声明任何方法——任何 HTTP 方法都落 404。
 *
 * <p>留着这个类只为在代码里钉住「不是遗漏，是不开通」；JWT 的 {@code roles} claim 由
 * {@code RoleQueryService} 读表，不需要对外 CRUD。
 */
@RestController
@RequestMapping("/api/v1/user/role")
public class RoleController {
}
