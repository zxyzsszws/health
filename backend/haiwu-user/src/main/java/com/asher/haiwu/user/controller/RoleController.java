package com.asher.haiwu.user.controller;

import com.asher.haiwu.user.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 角色表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/user/role")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService undefinedService;
}
