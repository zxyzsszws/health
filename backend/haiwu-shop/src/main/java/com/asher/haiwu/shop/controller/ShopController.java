package com.asher.haiwu.shop.controller;

import com.asher.haiwu.shop.service.ShopService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 店铺表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/shop/shop")
@RequiredArgsConstructor
public class ShopController {

    private final ShopService undefinedService;
}
