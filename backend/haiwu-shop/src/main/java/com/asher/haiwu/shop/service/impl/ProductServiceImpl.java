package com.asher.haiwu.shop.service.impl;

import com.asher.haiwu.shop.entity.Product;
import com.asher.haiwu.shop.mapper.ProductMapper;
import com.asher.haiwu.shop.service.ProductService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * PRODUCT 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class ProductServiceImpl extends ServiceImpl<ProductMapper, Product> implements ProductService {
}
