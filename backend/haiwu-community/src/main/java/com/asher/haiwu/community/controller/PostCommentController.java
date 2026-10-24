package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.appservice.CommentAppService;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.web.auth.RequiresPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;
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

    private final CommentAppService app;

    public record AcceptedRequest(@NotNull Boolean accepted) { }

    @PutMapping("/{id}/accepted")
    @RequiresPermission("community:comment:accept")
    public ApiResponse<Void> accepted(@PathVariable Long id, @Valid @RequestBody AcceptedRequest request) {
        app.accept(id, request.accepted()); return ApiResponse.ok(null);
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("community:comment:delete")
    public ApiResponse<Void> delete(@PathVariable Long id) { app.delete(id); return ApiResponse.ok(null); }
}
