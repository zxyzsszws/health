package com.asher.haiwu.user.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.user.appservice.RegionAppService;
import com.asher.haiwu.user.vo.RegionVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 地区字典（API接口文档.md §3.2），免鉴权——地址级联在登录前就要用。
 *
 * <p>三条路由都在网关白名单 {@code GET:/api/v1/user/region/**} 内（§2.3）。
 */
@RestController
@RequestMapping("/api/v1/user/region")
@RequiredArgsConstructor
public class RegionController {

    private final RegionAppService regionAppService;

    /** {@code parentId} 省略返回顶级（{@code region_level = 1}）。 */
    @GetMapping("/children")
    public ApiResponse<List<RegionVO>> children(@RequestParam(required = false) Long parentId) {
        return ApiResponse.ok(regionAppService.children(parentId));
    }

    @GetMapping("/{id}")
    public ApiResponse<RegionVO> one(@PathVariable Long id) {
        return ApiResponse.ok(regionAppService.one(id));
    }

    /** 自顶向下的祖先链，编辑地址时回填级联选择器。 */
    @GetMapping("/{id}/chain")
    public ApiResponse<List<RegionVO>> chain(@PathVariable Long id) {
        return ApiResponse.ok(regionAppService.chain(id));
    }
}
