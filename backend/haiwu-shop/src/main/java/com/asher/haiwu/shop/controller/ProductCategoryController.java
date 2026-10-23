package com.asher.haiwu.shop.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.shop.appservice.ProductCategoryAppService;
import com.asher.haiwu.shop.vo.CategoryNodeVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商品分类（API接口文档.md §3.3），免鉴权。
 */
@RestController
@RequestMapping("/api/v1/shop/product-category")
@RequiredArgsConstructor
public class ProductCategoryController {

    private final ProductCategoryAppService productCategoryAppService;

    @GetMapping("/tree")
    public ApiResponse<List<CategoryNodeVO>> tree() {
        return ApiResponse.ok(productCategoryAppService.tree());
    }
}
