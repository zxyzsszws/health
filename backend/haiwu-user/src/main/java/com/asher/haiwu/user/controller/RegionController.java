package com.asher.haiwu.user.controller;

import com.asher.haiwu.user.service.RegionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 地区字典表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/user/region")
@RequiredArgsConstructor
public class RegionController {

    private final RegionService undefinedService;
}
