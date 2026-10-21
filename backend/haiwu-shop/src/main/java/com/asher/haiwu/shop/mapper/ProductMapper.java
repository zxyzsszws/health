package com.asher.haiwu.shop.mapper;

import com.asher.haiwu.shop.entity.Product;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * PRODUCT 的数据访问接口。
 */
@Mapper
public interface ProductMapper extends BaseMapper<Product> {
}
