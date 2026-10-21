package com.asher.haiwu.health.controller;

import com.asher.haiwu.health.service.PhysicalExamReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 体检报告表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/health/physical-exam-report")
@RequiredArgsConstructor
public class PhysicalExamReportController {

    private final PhysicalExamReportService undefinedService;
}
