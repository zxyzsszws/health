package com.asher.haiwu.shop.service.impl;

import com.asher.haiwu.shop.entity.CartItem;
import com.asher.haiwu.shop.mapper.CartItemMapper;
import com.asher.haiwu.shop.service.CartItemService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * CART_ITEM 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class CartItemServiceImpl extends ServiceImpl<CartItemMapper, CartItem> implements CartItemService {
}
