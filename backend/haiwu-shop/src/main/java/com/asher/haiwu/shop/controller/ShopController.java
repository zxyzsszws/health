package com.asher.haiwu.shop.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.shop.appservice.ShopAppService;
import com.asher.haiwu.shop.vo.ProductCardVO;
import com.asher.haiwu.shop.vo.ShopVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 店铺（API接口文档.md §4.2.4），免鉴权。
 */
@RestController
@RequestMapping("/api/v1/shop/shop")
@RequiredArgsConstructor
public class ShopController {

    private final ShopAppService shopAppService;

    @GetMapping
    public ApiResponse<PageResult<ShopVO>> list(@Valid PageQuery pageQuery) {
        return ApiResponse.ok(shopAppService.list(pageQuery.getPage(), pageQuery.getPageSize()));
    }

    @GetMapping("/{id}")
    public ApiResponse<ShopVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(shopAppService.detail(id));
    }

    @GetMapping("/{id}/products")
    public ApiResponse<PageResult<ProductCardVO>> products(
        @PathVariable Long id,
        @RequestParam(required = false) String sortBy,
        @Valid PageQuery pageQuery) {
        return ApiResponse.ok(shopAppService.products(id, sortBy,
            pageQuery.getPage(), pageQuery.getPageSize()));
    }
}
