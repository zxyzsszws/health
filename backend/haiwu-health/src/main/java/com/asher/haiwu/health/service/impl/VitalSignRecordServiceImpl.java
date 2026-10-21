package com.asher.haiwu.health.service.impl;

import com.asher.haiwu.health.entity.VitalSignRecord;
import com.asher.haiwu.health.mapper.VitalSignRecordMapper;
import com.asher.haiwu.health.service.VitalSignRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * VITAL_SIGN_RECORD 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class VitalSignRecordServiceImpl extends ServiceImpl<VitalSignRecordMapper, VitalSignRecord> implements VitalSignRecordService {
}
