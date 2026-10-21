package com.asher.haiwu.common.api;

import java.io.Serializable;
import java.util.List;
import lombok.Data;

/**
 * 统一分页结果。
 */
@Data
public class PageResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private long total;
    private long page;
    private long pageSize;
    private List<T> records;

    public static <T> PageResult<T> of(long total, long page, long pageSize, List<T> records) {
        PageResult<T> r = new PageResult<>();
        r.total = total;
        r.page = page;
        r.pageSize = pageSize;
        r.records = records;
        return r;
    }
}
