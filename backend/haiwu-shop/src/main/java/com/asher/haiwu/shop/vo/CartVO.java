package com.asher.haiwu.shop.vo;

import java.util.List;
import lombok.Data;

/**
 * 购物车整车载荷（API接口文档.md §4.2.5）。
 *
 * <p>{@code groups} 按 {@code PRODUCT.shop_id} 分组，不是按品牌名匹配；金额一律服务端按
 * {@code checked=1} 的行计算。失效行仍出现在 {@code lines} 里但不参与 {@code summary}。
 */
@Data
public class CartVO {

    private List<CartGroupVO> groups;
    private CartSummaryVO summary;
}
