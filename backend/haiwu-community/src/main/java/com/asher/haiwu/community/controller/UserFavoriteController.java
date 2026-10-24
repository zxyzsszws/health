package com.asher.haiwu.community.controller;

import com.asher.haiwu.community.appservice.InteractionAppService;
import com.asher.haiwu.community.dto.InteractionRequest;
import com.asher.haiwu.common.api.*;
import com.asher.haiwu.web.auth.RequiresPermission;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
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

    private final InteractionAppService app;
    @PostMapping
    @RequiresPermission("community:favorite:edit")
    public ApiResponse<Void> favorite(@RequestBody InteractionRequest request) {
        app.favorite(request, true); return ApiResponse.ok(null);
    }
    @DeleteMapping
    @RequiresPermission("community:favorite:edit")
    public ApiResponse<Void> remove(@RequestParam String targetType, @RequestParam Long targetId) {
        app.favorite(new InteractionRequest(targetType, targetId, null), false); return ApiResponse.ok(null);
    }
    @GetMapping
    @RequiresPermission("community:favorite:view")
    public ApiResponse<PageResult<InteractionAppService.Favorite>> list(@RequestParam(required = false) String targetType, @Valid PageQuery query) {
        return ApiResponse.ok(app.favorites(targetType, query));
    }
}
