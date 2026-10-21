package com.asher.haiwu.user.controller;

import com.asher.haiwu.user.service.UserRoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户角色关联表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/user/user-role")
@RequiredArgsConstructor
public class UserRoleController {

    private final UserRoleService undefinedService;
}
