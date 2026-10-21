package com.asher.haiwu.shop.mapper;

import com.asher.haiwu.shop.entity.CartItem;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * CART_ITEM 的数据访问接口。
 */
@Mapper
public interface CartItemMapper extends BaseMapper<CartItem> {
}
