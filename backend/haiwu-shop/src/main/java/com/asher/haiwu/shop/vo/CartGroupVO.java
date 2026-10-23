package com.asher.haiwu.shop.vo;

import java.util.List;
import lombok.Data;

/** 购物车按店铺分组。 */
@Data
public class CartGroupVO {

    private Long shopId;
    private String shopName;
    private String shopType;
    private List<CartLineVO> lines;
}
