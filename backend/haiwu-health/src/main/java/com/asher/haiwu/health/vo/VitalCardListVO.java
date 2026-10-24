package com.asher.haiwu.health.vo;

import java.util.List;
import lombok.Data;

/**
 * 五卡响应包（API接口文档.md §4.3.2）：外层是 {@code records}，不是裸数组。
 */
@Data
public class VitalCardListVO {

    private List<VitalCardVO> records;
}
