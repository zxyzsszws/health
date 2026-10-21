package com.asher.haiwu.shop.service.impl;

import com.asher.haiwu.shop.entity.ProductCategory;
import com.asher.haiwu.shop.mapper.ProductCategoryMapper;
import com.asher.haiwu.shop.service.ProductCategoryService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * PRODUCT_CATEGORY 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class ProductCategoryServiceImpl extends ServiceImpl<ProductCategoryMapper, ProductCategory> implements ProductCategoryService {
}
