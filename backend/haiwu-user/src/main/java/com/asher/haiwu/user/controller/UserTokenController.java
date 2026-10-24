package com.asher.haiwu.user.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.user.appservice.AuthAppService;
import com.asher.haiwu.user.appservice.SessionAppService;
import com.asher.haiwu.user.vo.UserSessionVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 我的会话（API接口文档.md §2.6）。
 *
 * <p>只读 + 吊销：<b>没有裸 POST</b>——令牌只能由 {@code /auth/*} 签发（§4.1「不登记」清单
 * 明写 {@code /user-token} 的裸 POST），这里故意不建写侧路由。
 */
@RestController
@RequestMapping("/api/v1/user/user-token")
@RequiredArgsConstructor
public class UserTokenController {

    private final SessionAppService sessionAppService;
    private final AuthAppService authAppService;

    /** 分页（§1.8：page 1 起、pageSize 默认 20 上限 50），含已吊销行，按创建时间倒序。 */
    @GetMapping
    @RequiresPermission("user:session:view")
    public ApiResponse<PageResult<UserSessionVO>> page(@Validated PageQuery query) {
        return ApiResponse.ok(sessionAppService.page(UserContextInterceptor.current().requireUserId(), query));
    }

    /** 吊销指定会话；不是本人的或已吊销的一律静默成功（不泄露他人会话是否存在）。 */
    @DeleteMapping("/{id}")
    @RequiresPermission("user:session:revoke")
    public ApiResponse<Void> revoke(@PathVariable Long id) {
        authAppService.revokeSessionById(id, UserContextInterceptor.current().requireUserId());
        return ApiResponse.ok(null);
    }
}
