package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.service.CommunityPostService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 社区帖子表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/community/community-post")
@RequiredArgsConstructor
public class CommunityPostController {

    private final CommunityPostService undefinedService;
}
