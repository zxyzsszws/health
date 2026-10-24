package com.asher.haiwu.user.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.user.appservice.UserAppService;
import com.asher.haiwu.user.dto.UserProfileUpdateRequest;
import com.asher.haiwu.user.vo.MemberStatsVO;
import com.asher.haiwu.user.vo.UserProfileVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人中心（API接口文档.md §4.1.1–§4.1.3），资源段 {@code /user}，三条路由都在 {@code /api/v1/user/user/**}。
 *
 * <p>没有 {@code GET/POST /api/v1/user/user} 的裸 CRUD——§4.1 只登记了 {@code /me} 与
 * {@code /member-stats}；按 id 查他人资料的能力在内部接口（§5.3 brief），不在这里。
 */
@RestController
@RequestMapping("/api/v1/user/user")
@RequiredArgsConstructor
public class UserController {

    private final UserAppService userAppService;

    @GetMapping("/me")
    @RequiresPermission("user:profile:view")
    public ApiResponse<UserProfileVO> me() {
        return ApiResponse.ok(userAppService.me(UserContextInterceptor.current().requireUserId()));
    }

    /** 部分更新，{@code data} 返回 null，前端重新拉 me（§4.1.2）。 */
    @PutMapping("/me")
    @RequiresPermission("user:profile:edit")
    public ApiResponse<Void> updateMe(@Valid @RequestBody UserProfileUpdateRequest request) {
        userAppService.updateMe(UserContextInterceptor.current().requireUserId(), request);
        return ApiResponse.ok(null);
    }

    @GetMapping("/member-stats")
    @RequiresPermission("user:member-stats:view")
    public ApiResponse<MemberStatsVO> memberStats() {
        return ApiResponse.ok(userAppService.memberStats(UserContextInterceptor.current().requireUserId()));
    }
}
