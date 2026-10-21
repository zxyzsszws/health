package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.service.UserFavoriteService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 收藏表（帖子/商品/店铺统一） 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/community/user-favorite")
@RequiredArgsConstructor
public class UserFavoriteController {

    private final UserFavoriteService undefinedService;
}
