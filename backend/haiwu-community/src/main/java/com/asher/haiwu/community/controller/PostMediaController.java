package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.service.PostMediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 帖子媒体表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/community/post-media")
@RequiredArgsConstructor
public class PostMediaController {

    private final PostMediaService undefinedService;
}
