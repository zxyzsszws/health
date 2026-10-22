package com.asher.haiwu.user.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.user.appservice.SysConfigPublicAppService;
import com.asher.haiwu.user.vo.SysConfigPublicVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务阈值下发（API接口文档.md §3.1），免鉴权——前端启动即需阈值（购物车免运费门槛、商城首页配置）。
 *
 * <p>资源登记在 §4.1 的 {@code /api/v1/user/sys-config}，但**只有 {@code /public} 这一条路由**：
 * SYS_CONFIG 的裸 CRUD 不对外（17 键里有社区/商城的运营参数，写侧本期走 SQL）。
 */
@RestController
@RequestMapping("/api/v1/user/sys-config")
@RequiredArgsConstructor
public class SysConfigController {

    private final SysConfigPublicAppService sysConfigPublicAppService;

    @GetMapping("/public")
    public ApiResponse<SysConfigPublicVO> publicConfig() {
        return ApiResponse.ok(sysConfigPublicAppService.publicConfig());
    }
}
