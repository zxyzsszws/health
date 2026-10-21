package com.asher.haiwu.user.controller;

import com.asher.haiwu.user.service.UserTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 刷新令牌与会话表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/user/user-token")
@RequiredArgsConstructor
public class UserTokenController {

    private final UserTokenService undefinedService;
}
