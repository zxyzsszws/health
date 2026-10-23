package com.asher.haiwu.shop.vo;

import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 订单列表项（API接口文档.md §4.2.8）：{@link OrderCardVO} 公共块 + 商品行。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrderCardListVO extends OrderCardVO {

    private List<OrderCardItemVO> items;
}
