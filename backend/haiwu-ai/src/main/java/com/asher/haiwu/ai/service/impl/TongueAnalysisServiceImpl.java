package com.asher.haiwu.ai.service.impl;

import com.asher.haiwu.ai.entity.TongueAnalysis;
import com.asher.haiwu.ai.mapper.TongueAnalysisMapper;
import com.asher.haiwu.ai.service.TongueAnalysisService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * TONGUE_ANALYSIS 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class TongueAnalysisServiceImpl extends ServiceImpl<TongueAnalysisMapper, TongueAnalysis> implements TongueAnalysisService {
}
