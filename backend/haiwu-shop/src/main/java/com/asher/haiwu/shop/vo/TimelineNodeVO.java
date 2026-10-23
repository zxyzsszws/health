package com.asher.haiwu.shop.vo;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 时间轴节点，源 {@code ORDER_MAIN.timeline_json}（API接口文档.md §4.2.10）。
 *
 * <p>{@code nodeCode} 取值是十二值常量，不得新增：{@code submit pay preparing outbound transport
 * delivering received completed timeout_close cancelled refund remind_ship}。
 * 前端 {@code currentIdx} = {@code isDone=true} 的最大 {@code sortOrder}，不由前端猜。
 */
@Data
public class TimelineNodeVO {

    private String nodeCode;
    private String nodeLabel;
    private LocalDateTime happenedAt;
    private Boolean isDone;
    private String operatorType;
    private Integer sortOrder;
    private String remark;
}
