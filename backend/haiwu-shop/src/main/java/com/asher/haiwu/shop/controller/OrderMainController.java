package com.asher.haiwu.shop.controller;

import com.asher.haiwu.shop.service.OrderMainService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 订单主表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/shop/order-main")
@RequiredArgsConstructor
public class OrderMainController {

    private final OrderMainService undefinedService;
}
