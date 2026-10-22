package com.asher.haiwu.user.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.user.appservice.AuthAppService;
import com.asher.haiwu.user.dto.LoginRequest;
import com.asher.haiwu.user.dto.RefreshRequest;
import com.asher.haiwu.user.dto.VerificationCodeRequest;
import com.asher.haiwu.user.support.ClientIpSupport;
import com.asher.haiwu.user.vo.AuthUserVO;
import com.asher.haiwu.user.vo.CaptchaSendVO;
import com.asher.haiwu.user.vo.LoginResponseVO;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 鉴权接口（API接口文档.md §2.6）。
 *
 * <p>控制器只做协议转换，编排在 {@link AuthAppService}（后端完整路线 §1）。前三条在网关白名单内
 * （§2.3），{@code logout}/{@code me} 需要登录态，当前用户只从 {@code X-User-Id} 取（§2.2），
 * 不接受请求体里的 userId。
 */
@RestController
@RequestMapping("/api/v1/user/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthAppService authAppService;

    @PostMapping("/verification-code")
    public ApiResponse<CaptchaSendVO> sendVerificationCode(@Valid @RequestBody VerificationCodeRequest request,
                                                           HttpServletRequest servletRequest) {
        return ApiResponse.ok(authAppService.sendVerificationCode(request, ClientIpSupport.resolve(servletRequest)));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponseVO> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        return ApiResponse.ok(authAppService.login(request, ClientIpSupport.resolve(servletRequest)));
    }

    @PostMapping("/refresh")
    public ApiResponse<LoginResponseVO> refresh(@Valid @RequestBody RefreshRequest request, HttpServletRequest servletRequest) {
        return ApiResponse.ok(authAppService.refresh(request, ClientIpSupport.resolve(servletRequest)));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshRequest request) {
        authAppService.logout(request, UserContextInterceptor.current().requireUserId());
        return ApiResponse.ok(null);
    }

    @GetMapping("/me")
    public ApiResponse<AuthUserVO> me() {
        return ApiResponse.ok(authAppService.currentUser(UserContextInterceptor.current().requireUserId()));
    }
}
