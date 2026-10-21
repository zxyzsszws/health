package com.asher.haiwu.shop.service.impl;

import com.asher.haiwu.shop.entity.Payment;
import com.asher.haiwu.shop.mapper.PaymentMapper;
import com.asher.haiwu.shop.service.PaymentService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * PAYMENT 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class PaymentServiceImpl extends ServiceImpl<PaymentMapper, Payment> implements PaymentService {
}
