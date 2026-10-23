package com.asher.haiwu.shop.vo;

import lombok.Data;

/** 发票快照（API接口文档.md §4.2.10）：只落三列，无开票进度查询（§7 第 4 条）。 */
@Data
public class InvoiceVO {

    private String titleType;
    private String title;
    private String taxNo;
}
