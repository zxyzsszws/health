package com.asher.haiwu.community.service.impl;

import com.asher.haiwu.community.entity.SensitiveWord;
import com.asher.haiwu.community.mapper.SensitiveWordMapper;
import com.asher.haiwu.community.service.SensitiveWordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * SENSITIVE_WORD 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class SensitiveWordServiceImpl extends ServiceImpl<SensitiveWordMapper, SensitiveWord> implements SensitiveWordService {
}
