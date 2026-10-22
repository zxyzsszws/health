package com.asher.haiwu.common.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.io.Serializable;
import lombok.Data;

/**
 * 统一分页请求参数（API接口文档.md §1.8）：1 起页、默认 20 条、上限 50。
 *
 * <p>越界报 {@code 400}，由 {@code @Min}/{@code @Max} 交给参数校验；各接口把这几个字段平铺在
 * query string 上，控制器直接接收本对象即可（{@code @Valid PageQuery}）。
 */
@Data
public class PageQuery implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;

    @Min(value = 1, message = "页码最小为 1")
    private int page = DEFAULT_PAGE;

    @Min(value = 1, message = "每页条数需在 1–50 之间")
    @Max(value = MAX_PAGE_SIZE, message = "每页条数需在 1–50 之间")
    private int pageSize = DEFAULT_PAGE_SIZE;
}