package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.appservice.CommunityPostAppService;
import com.asher.haiwu.community.dto.PostPublishRequest;
import com.asher.haiwu.community.vo.CommunityViews.*;
import com.asher.haiwu.common.api.*;
import com.asher.haiwu.web.auth.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.*;

/**
 * 社区帖子表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/community/community-post")
@RequiredArgsConstructor
public class CommunityPostController {

    private final CommunityPostAppService app;
    private final com.asher.haiwu.community.appservice.CommentAppService comments;

    @GetMapping
    public ApiResponse<PageResult<Post>> feed(@Valid PageQuery query,
        @RequestParam(required = false) Long topicId, @RequestParam(required = false) String type,
        @RequestParam(defaultValue = "latest") String sortBy) {
        return ApiResponse.ok(app.feed(query, topicId, type, sortBy));
    }

    @GetMapping("/mine")
    @RequiresPermission("community:post:view-own")
    public ApiResponse<PageResult<Mine>> mine(@Valid PageQuery query, @RequestParam(required = false) String status) {
        return ApiResponse.ok(app.mine(query, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<Detail> detail(@PathVariable Long id) {
        var result = app.detail(id); result.setAnswers(comments.answers(id)); return ApiResponse.ok(result);
    }

    @GetMapping("/{id}/comments")
    public ApiResponse<PageResult<Comment>> comments(@PathVariable Long id, @Valid PageQuery query) {
        return ApiResponse.ok(comments.list(id, query));
    }

    @PostMapping("/{id}/comments")
    @RequiresPermission("community:comment:create")
    public ApiResponse<Comment> comment(@PathVariable Long id, @RequestBody com.asher.haiwu.community.dto.CommentCreateRequest request) {
        return ApiResponse.ok(comments.create(id, request));
    }

    @PostMapping
    @RequiresPermission("community:post:create")
    public ApiResponse<Published> publish(@RequestBody PostPublishRequest request) { return ApiResponse.ok(app.publish(request)); }

    @DeleteMapping("/{id}")
    @RequiresPermission("community:post:delete")
    public ApiResponse<Void> delete(@PathVariable Long id) { app.delete(id); return ApiResponse.ok(null); }
}
