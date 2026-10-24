package com.asher.haiwu.ai.vo;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 建记录的即时回执（API接口文档.md §4.4.1 {@code POST} 响应）。
 *
 * <p>只回 {@code id}/{@code status}/{@code progress}/{@code captureTime} 四项——调用方拿 {@code id}
 * 去提交问卷，其余字段读 {@code GET /{id}}。建记录与读记录是两个场景，回执不塞整份记录对象。
 */
@Data
public class TongueRecordBriefVO {

    private Long id;
    private String status;
    private Integer progress;
    private LocalDateTime captureTime;
}
