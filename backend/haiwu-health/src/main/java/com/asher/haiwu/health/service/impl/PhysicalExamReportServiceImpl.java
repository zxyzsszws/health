package com.asher.haiwu.health.service.impl;

import com.asher.haiwu.health.entity.PhysicalExamReport;
import com.asher.haiwu.health.mapper.PhysicalExamReportMapper;
import com.asher.haiwu.health.service.PhysicalExamReportService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * PHYSICAL_EXAM_REPORT 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class PhysicalExamReportServiceImpl extends ServiceImpl<PhysicalExamReportMapper, PhysicalExamReport> implements PhysicalExamReportService {
}
