package com.asher.haiwu.ai.controller;

import com.asher.haiwu.ai.service.TongueAnalysisService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 舌象分析结果表 的 HTTP 入口，接口契约待 API接口文档.md 定稿。
 */
@RestController
@RequestMapping("/api/v1/ai/tongue-analysis")
@RequiredArgsConstructor
public class TongueAnalysisController {

    private final TongueAnalysisService undefinedService;
}
