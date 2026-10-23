package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/** 下单结果（API接口文档.md §4.2.7）。 */
@Data
public class OrderCreateVO {

    private Long id;
    private String orderNo;
    private String status;
    private BigDecimal payAmount;
    private LocalDateTime payDeadlineAt;
    private String payNo;
}
