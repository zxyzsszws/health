package com.asher.haiwu.shop.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.shop.appservice.OrderAppService;
import com.asher.haiwu.shop.dto.OrderCancelRequest;
import com.asher.haiwu.shop.dto.OrderCreateRequest;
import com.asher.haiwu.shop.dto.OrderPreviewRequest;
import com.asher.haiwu.shop.dto.OrderRemarkRequest;
import com.asher.haiwu.shop.vo.OrderCardListVO;
import com.asher.haiwu.shop.vo.OrderCreateVO;
import com.asher.haiwu.shop.vo.OrderDetailVO;
import com.asher.haiwu.shop.vo.OrderPreviewVO;
import com.asher.haiwu.shop.vo.OrderStatusCountVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 订单（API接口文档.md §4.2.6–§4.2.11），全部限本人。
 *
 * <p>三个动作（取消/确认收货/催发货）统一返回 {@code data: null}，前端重新拉详情——
 * 让前端拿到「动作后的订单」就得在响应里塞一份快照，而快照与随后拉的详情容易不一致；
 * 统一「动作 → 重拉」只有一条真相来源。
 */
@RestController
@RequestMapping("/api/v1/shop/order-main")
@RequiredArgsConstructor
public class OrderMainController {

    private final OrderAppService orderAppService;

    /** 结算预览，金额唯一权威（§4.2.6，R8）。 */
    @PostMapping("/preview")
    @RequiresPermission("shop:order:create")
    public ApiResponse<OrderPreviewVO> preview(@Valid @RequestBody OrderPreviewRequest request) {
        return ApiResponse.ok(orderAppService.preview(
            UserContextInterceptor.current().requireUserId(), request));
    }

    /** 下单（§4.2.7）。{@code clientToken} 幂等，重复提交回放首次结果。 */
    @PostMapping
    @RequiresPermission("shop:order:create")
    public ApiResponse<OrderCreateVO> create(@Valid @RequestBody OrderCreateRequest request) {
        return ApiResponse.ok(orderAppService.create(
            UserContextInterceptor.current().requireUserId(), request));
    }

    @GetMapping
    @RequiresPermission("shop:order:view")
    public ApiResponse<PageResult<OrderCardListVO>> list(
        @RequestParam(required = false) String status,
        @Valid PageQuery pageQuery) {
        return ApiResponse.ok(orderAppService.list(UserContextInterceptor.current().requireUserId(),
            status, pageQuery.getPage(), pageQuery.getPageSize()));
    }

    /** 订单页 tab 角标（§4.2.9）。字面量路径优先于 {@code /{id}}。 */
    @GetMapping("/status-count")
    @RequiresPermission("shop:order:view")
    public ApiResponse<OrderStatusCountVO> statusCount() {
        return ApiResponse.ok(orderAppService.statusCount(
            UserContextInterceptor.current().requireUserId()));
    }

    @GetMapping("/{id}")
    @RequiresPermission("shop:order:view")
    public ApiResponse<OrderDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(orderAppService.detail(
            UserContextInterceptor.current().requireUserId(), id));
    }

    @PostMapping("/{id}/cancel")
    @RequiresPermission("shop:order:edit")
    public ApiResponse<Void> cancel(@PathVariable Long id,
        @Valid @RequestBody(required = false) OrderCancelRequest request) {
        orderAppService.cancel(UserContextInterceptor.current().requireUserId(), id,
            request == null ? new OrderCancelRequest() : request);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/confirm-receipt")
    @RequiresPermission("shop:order:edit")
    public ApiResponse<Void> confirmReceipt(@PathVariable Long id) {
        orderAppService.confirmReceipt(UserContextInterceptor.current().requireUserId(), id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/remind-ship")
    @RequiresPermission("shop:order:edit")
    public ApiResponse<Void> remindShip(@PathVariable Long id) {
        orderAppService.remindShip(UserContextInterceptor.current().requireUserId(), id);
        return ApiResponse.ok(null);
    }

    @PutMapping("/{id}/remark")
    @RequiresPermission("shop:order:edit")
    public ApiResponse<Void> updateRemark(@PathVariable Long id,
        @Valid @RequestBody OrderRemarkRequest request) {
        orderAppService.updateRemark(UserContextInterceptor.current().requireUserId(), id, request);
        return ApiResponse.ok(null);
    }
}
