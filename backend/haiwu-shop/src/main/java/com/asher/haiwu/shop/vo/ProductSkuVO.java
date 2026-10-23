package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

/**
 * 商详 SKU 行（API接口文档.md §4.2.3）。
 *
 * <p>{@code specComboKey} 物理上不存在于本 VO——它是 DB 的索引兜底列，**不外泄**（§1.10）。
 */
@Data
public class ProductSkuVO {

    private Long id;
    private String skuCode;
    private String skuName;
    private String specText;
    private List<String> specPath;
    private BigDecimal price;
    private BigDecimal marketPrice;
    private Integer stock;
    private Integer sales;
    private Integer weightGram;
    private String status;
}
