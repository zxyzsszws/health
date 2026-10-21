package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.service.CommunityTopicService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 社区话题表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/community/community-topic")
@RequiredArgsConstructor
public class CommunityTopicController {

    private final CommunityTopicService undefinedService;
}
