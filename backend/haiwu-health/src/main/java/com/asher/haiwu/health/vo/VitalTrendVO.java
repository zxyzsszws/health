package com.asher.haiwu.health.vo;

import java.util.List;
import lombok.Data;

/**
 * 趋势响应（API接口文档.md §4.3.2）。
 *
 * <p>同类型同时刻允许多条（{@code VITAL_SIGN_RECORD} 无唯一键），这里**按 {@code measured_at}
 * 升序返回全部点**，同一日内取哪一条由前端决定（§4.3.2 原文）。
 */
@Data
public class VitalTrendVO {

    private String type;
    private String unit;
    private Integer days;
    private List<VitalPointVO> points;
}
