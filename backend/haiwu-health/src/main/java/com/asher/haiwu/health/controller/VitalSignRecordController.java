package com.asher.haiwu.health.controller;

import com.asher.haiwu.health.service.VitalSignRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 体征记录表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/health/vital-sign-record")
@RequiredArgsConstructor
public class VitalSignRecordController {

    private final VitalSignRecordService undefinedService;
}
