package com.asher.haiwu.health.controller;

import com.asher.haiwu.health.service.CarePlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 调理方案表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/health/care-plan")
@RequiredArgsConstructor
public class CarePlanController {

    private final CarePlanService undefinedService;
}
