package com.asher.haiwu.user.service.impl;

import com.asher.haiwu.user.entity.VerificationCode;
import com.asher.haiwu.user.mapper.VerificationCodeMapper;
import com.asher.haiwu.user.service.VerificationCodeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * VERIFICATION_CODE 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class VerificationCodeServiceImpl extends ServiceImpl<VerificationCodeMapper, VerificationCode> implements VerificationCodeService {
}
