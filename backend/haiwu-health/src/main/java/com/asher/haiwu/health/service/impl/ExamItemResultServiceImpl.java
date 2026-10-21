package com.asher.haiwu.health.service.impl;

import com.asher.haiwu.health.entity.ExamItemResult;
import com.asher.haiwu.health.mapper.ExamItemResultMapper;
import com.asher.haiwu.health.service.ExamItemResultService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * EXAM_ITEM_RESULT 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class ExamItemResultServiceImpl extends ServiceImpl<ExamItemResultMapper, ExamItemResult> implements ExamItemResultService {
}
