package com.asher.haiwu.shop.service.impl;

import com.asher.haiwu.shop.entity.Shop;
import com.asher.haiwu.shop.mapper.ShopMapper;
import com.asher.haiwu.shop.service.ShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * SHOP 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements ShopService {
}
