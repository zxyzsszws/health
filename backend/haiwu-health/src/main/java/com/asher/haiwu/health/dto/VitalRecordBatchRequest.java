package com.asher.haiwu.health.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

/**
 * 批量体征录入（API接口文档.md §4.3.2）：≤200 条，任一条非法整批拒绝（同一个事务）。
 *
 * <p>不做「部分成功」——设备/导入类批量写入才会需要逐条结果，而 v1.5 只接受手工录入，
 * 部分成功的语义只会让前端更难解释「哪几条没进库」。
 */
@Data
public class VitalRecordBatchRequest {

    @NotEmpty(message = "批量录入至少 1 条")
    @Size(max = 200, message = "批量录入最多 200 条")
    @Valid
    private List<VitalRecordCreateRequest> records;
}
