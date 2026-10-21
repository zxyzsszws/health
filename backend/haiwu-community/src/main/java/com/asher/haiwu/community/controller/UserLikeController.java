package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.service.UserLikeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 点赞表（行数超 5000 万后可按 user_id 哈希分片，§1.5） 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/community/user-like")
@RequiredArgsConstructor
public class UserLikeController {

    private final UserLikeService undefinedService;
}
