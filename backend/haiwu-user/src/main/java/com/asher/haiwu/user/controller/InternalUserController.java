package com.asher.haiwu.user.controller;

import com.asher.haiwu.client.UserClient;
import com.asher.haiwu.client.dto.AddressSnapshotVO;
import com.asher.haiwu.client.dto.GrowthGrantRequest;
import com.asher.haiwu.client.dto.PointBalanceVO;
import com.asher.haiwu.client.dto.PointsChangeRequest;
import com.asher.haiwu.client.dto.UserAvailabilityVO;
import com.asher.haiwu.client.dto.UserBasicsVO;
import com.asher.haiwu.client.dto.UserBriefVO;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.user.appservice.AddressAppService;
import com.asher.haiwu.user.appservice.InternalAppService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口（API接口文档.md §5.1/§5.3），实现 {@code UserClient} 的五个方法对应的路由。
 *
 * <p>三条约束（§5.1）：路径 {@code /internal/v1/**} 不带服务段、不经网关路由；
 * {@code X-Internal-Token} 由 {@code InternalTokenFilter} 把守（缺失/不匹配 → HTTP 403）；
 * 操作对象一律是显式 {@code userId} 入参，**不读 {@code X-User-Id}**——这里的调用方是服务，
 * 网关注入的头在这条链路上没有语义。
 *
 * <p>不直接 {@code implements UserClient}：Feign 接口上的 {@code @FeignClient} 注解会被
 * Spring MVC 的注解解析连带读起（{@code name}/{@code contextId} 等属性对控制器无意义），
 * 方法签名与路径逐一对齐即可，契约由 {@code UserClient} 本身约束两端。
 */
@RestController
@RequiredArgsConstructor
public class InternalUserController {

    private final InternalAppService internalAppService;
    private final AddressAppService addressAppService;

    @GetMapping("/internal/v1/users/brief")
    public ApiResponse<List<UserBriefVO>> briefUsers(@RequestParam("userIds") List<Long> userIds) {
        return ApiResponse.ok(internalAppService.briefUsers(userIds));
    }

    @GetMapping("/internal/v1/users/{userId}/availability")
    public ApiResponse<UserAvailabilityVO> checkAvailability(@PathVariable("userId") Long userId) {
        return ApiResponse.ok(internalAppService.checkAvailability(userId));
    }

    @GetMapping("/internal/v1/addresses/{addressId}/snapshot")
    public ApiResponse<AddressSnapshotVO> addressSnapshot(@PathVariable("addressId") Long addressId,
                                                          @RequestParam("userId") Long userId) {
        return ApiResponse.ok(addressAppService.snapshot(addressId, userId));
    }

    @PostMapping("/internal/v1/points/change")
    public ApiResponse<PointBalanceVO> changePoints(@Valid @RequestBody PointsChangeRequest request) {
        return ApiResponse.ok(internalAppService.changePoints(request));
    }

    @GetMapping("/internal/v1/points/{userId}/balance")
    public ApiResponse<PointBalanceVO> pointBalance(@PathVariable("userId") Long userId) {
        return ApiResponse.ok(internalAppService.pointBalance(userId));
    }

    @PostMapping("/internal/v1/growth/grant")
    public ApiResponse<PointBalanceVO> grantGrowth(@Valid @RequestBody GrowthGrantRequest request) {
        return ApiResponse.ok(internalAppService.grantGrowth(request));
    }

    /**
     * #7 健康域取建档默认 {@code gender} 与年龄派生所需的 {@code birthDate}（§5.2）。
     * 用户不存在时 {@code data} 为 {@code null}——调用方按「无默认值」降级。
     */
    @GetMapping("/internal/v1/users/{userId}/basics")
    public ApiResponse<UserBasicsVO> userBasics(@PathVariable("userId") Long userId) {
        return ApiResponse.ok(internalAppService.userBasics(userId));
    }
}
