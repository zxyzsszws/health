package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.appservice.InteractionAppService;
import com.asher.haiwu.community.dto.InteractionRequest;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.web.auth.RequiresPermission;
import java.util.List;
import org.springframework.web.bind.annotation.*;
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

    private final InteractionAppService app;
    @PostMapping
    @RequiresPermission("community:like:edit")
    public ApiResponse<Void> like(@RequestBody InteractionRequest request) {
        app.like(request.targetType(), request.targetId(), true); return ApiResponse.ok(null);
    }
    @DeleteMapping
    @RequiresPermission("community:like:edit")
    public ApiResponse<Void> unlike(@RequestParam String targetType, @RequestParam Long targetId) {
        app.like(targetType, targetId, false); return ApiResponse.ok(null);
    }
    @GetMapping("/status")
    @RequiresPermission("community:like:edit")
    public ApiResponse<List<InteractionAppService.LikeStatus>> status(@RequestParam String targetType, @RequestParam List<Long> targetIds) {
        return ApiResponse.ok(app.status(targetType, targetIds));
    }
}
