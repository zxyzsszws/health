package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.service.PostCommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 帖子评论表（含楼中楼与专家解答） 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/community/post-comment")
@RequiredArgsConstructor
public class PostCommentController {

    private final PostCommentService undefinedService;
}
