package com.asher.haiwu.shop.service.impl;

import com.asher.haiwu.shop.entity.OrderMain;
import com.asher.haiwu.shop.mapper.OrderMainMapper;
import com.asher.haiwu.shop.service.OrderMainService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * ORDER_MAIN 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class OrderMainServiceImpl extends ServiceImpl<OrderMainMapper, OrderMain> implements OrderMainService {
}
