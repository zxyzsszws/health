package com.asher.haiwu.user.controller;

import com.asher.haiwu.user.service.AddressService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 收货地址表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/user/address")
@RequiredArgsConstructor
public class AddressController {

    private final AddressService undefinedService;
}
