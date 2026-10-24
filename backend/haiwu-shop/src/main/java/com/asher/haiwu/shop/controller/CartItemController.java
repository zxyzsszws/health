package com.asher.haiwu.shop.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.shop.appservice.CartAppService;
import com.asher.haiwu.shop.dto.CartAddRequest;
import com.asher.haiwu.shop.dto.CartBatchRemoveRequest;
import com.asher.haiwu.shop.dto.CartCheckedRequest;
import com.asher.haiwu.shop.dto.CartMergeRequest;
import com.asher.haiwu.shop.dto.CartQuantityRequest;
import com.asher.haiwu.shop.vo.CartVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 购物车（API接口文档.md §4.2.5），全部限本人。
 *
 * <p>{@code skuId} 走路径参数而不是请求体：删除/改数量/勾选三组动作都作用于「我的某一行」，
 * 路径语义比 body 更直观，也让网关日志能直接看出操作对象。
 */
@RestController
@RequestMapping("/api/v1/shop/cart-item")
@RequiredArgsConstructor
public class CartItemController {

    private final CartAppService cartAppService;

    @GetMapping
    @RequiresPermission("shop:cart:view")
    public ApiResponse<CartVO> view() {
        return ApiResponse.ok(cartAppService.view(UserContextInterceptor.current().requireUserId()));
    }

    @PostMapping
    @RequiresPermission("shop:cart:edit")
    public ApiResponse<Void> add(@Valid @RequestBody CartAddRequest request) {
        cartAppService.add(UserContextInterceptor.current().requireUserId(), request);
        return ApiResponse.ok(null);
    }

    @PutMapping("/{skuId}")
    @RequiresPermission("shop:cart:edit")
    public ApiResponse<Void> updateQuantity(@PathVariable Long skuId,
        @Valid @RequestBody CartQuantityRequest request) {
        cartAppService.updateQuantity(UserContextInterceptor.current().requireUserId(), skuId, request);
        return ApiResponse.ok(null);
    }

    @PutMapping("/{skuId}/checked")
    @RequiresPermission("shop:cart:edit")
    public ApiResponse<Void> updateChecked(@PathVariable Long skuId,
        @Valid @RequestBody CartCheckedRequest request) {
        cartAppService.updateChecked(UserContextInterceptor.current().requireUserId(), skuId, request);
        return ApiResponse.ok(null);
    }

    @PutMapping("/check-all")
    @RequiresPermission("shop:cart:edit")
    public ApiResponse<Void> checkAll(@Valid @RequestBody CartCheckedRequest request) {
        cartAppService.updateCheckedAll(UserContextInterceptor.current().requireUserId(), request);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/{skuId}")
    @RequiresPermission("shop:cart:delete")
    public ApiResponse<Void> remove(@PathVariable Long skuId) {
        cartAppService.remove(UserContextInterceptor.current().requireUserId(), skuId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/batch-remove")
    @RequiresPermission("shop:cart:delete")
    public ApiResponse<Void> batchRemove(@Valid @RequestBody CartBatchRemoveRequest request) {
        cartAppService.batchRemove(UserContextInterceptor.current().requireUserId(), request);
        return ApiResponse.ok(null);
    }

    @PostMapping("/merge")
    @RequiresPermission("shop:cart:edit")
    public ApiResponse<Void> merge(@Valid @RequestBody CartMergeRequest request) {
        cartAppService.merge(UserContextInterceptor.current().requireUserId(), request);
        return ApiResponse.ok(null);
    }
}
