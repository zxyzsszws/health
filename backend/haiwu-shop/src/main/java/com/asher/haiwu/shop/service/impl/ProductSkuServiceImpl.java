package com.asher.haiwu.shop.service.impl;

import com.asher.haiwu.shop.entity.ProductSku;
import com.asher.haiwu.shop.mapper.ProductSkuMapper;
import com.asher.haiwu.shop.service.ProductSkuService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * PRODUCT_SKU 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class ProductSkuServiceImpl extends ServiceImpl<ProductSkuMapper, ProductSku> implements ProductSkuService {
}
