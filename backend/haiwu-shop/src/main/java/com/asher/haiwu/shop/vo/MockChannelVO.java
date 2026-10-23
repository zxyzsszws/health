package com.asher.haiwu.shop.vo;

import lombok.Data;

/** mock 支付渠道占位（API接口文档.md §4.2.12）。 */
@Data
public class MockChannelVO {

    private Boolean mock;
    private String hint;
}
