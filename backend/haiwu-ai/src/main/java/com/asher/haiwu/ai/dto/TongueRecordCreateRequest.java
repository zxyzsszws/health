package com.asher.haiwu.ai.dto;

import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 开始一次测评（API接口文档.md §4.4.1 {@code POST /api/v1/ai/tongue-record}）。
 *
 * <p><b>全部字段可选</b>：v1.5 无图像采集，{@code captureTime} 缺省取服务端当前时间
 * （落 {@code capture_time NOT NULL} 列），{@code captureSource} 缺省 {@code camera}
 * （CHECK 只允许 {@code camera}/{@code upload}，R12 沿用 {@code camera} 表示「问卷自评记录」）。
 *
 * <p>⚠ {@code imageFileId} **刻意不在入参里**：R12 定稿恒 {@code "0"}，前端传什么都无效，
 * 类型层面就不给伪造的机会（与 {@code VitalRecordCreateRequest} 不接受 {@code deviceName} 同一取舍）。
 */
@Data
public class TongueRecordCreateRequest {

    /** 缺省取服务端当前时间；未来时间 → 400（与体征的 3103 同口径）。 */
    private LocalDateTime captureTime;

    /** {@code camera} / {@code upload}，其余 → 400。 */
    @Size(max = 16, message = "采集方式过长")
    private String captureSource;

    /** 落 {@code device_info varchar(128)}；缺省时取 {@code environment.device}。 */
    @Size(max = 128, message = "设备信息最多 128 字")
    private String deviceInfo;

    /** 落 {@code environment_json}（json 列）；三项全空时存 {@code null}。 */
    private Environment environment;

    @Data
    public static class Environment {
        @Size(max = 64, message = "设备名过长")
        private String device;
        @Size(max = 64, message = "光照描述过长")
        private String light;
        @Size(max = 32, message = "距离描述过长")
        private String distance;
    }
}
