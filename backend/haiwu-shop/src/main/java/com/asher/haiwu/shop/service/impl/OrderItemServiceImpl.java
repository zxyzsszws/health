package com.asher.haiwu.shop.service.impl;

import com.asher.haiwu.shop.entity.OrderItem;
import com.asher.haiwu.shop.mapper.OrderItemMapper;
import com.asher.haiwu.shop.service.OrderItemService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * ORDER_ITEM 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class OrderItemServiceImpl extends ServiceImpl<OrderItemMapper, OrderItem> implements OrderItemService {
}
