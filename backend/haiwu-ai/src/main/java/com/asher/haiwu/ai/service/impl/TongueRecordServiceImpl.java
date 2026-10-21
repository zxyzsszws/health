package com.asher.haiwu.ai.service.impl;

import com.asher.haiwu.ai.entity.TongueRecord;
import com.asher.haiwu.ai.mapper.TongueRecordMapper;
import com.asher.haiwu.ai.service.TongueRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * TONGUE_RECORD 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class TongueRecordServiceImpl extends ServiceImpl<TongueRecordMapper, TongueRecord> implements TongueRecordService {
}
