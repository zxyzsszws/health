package com.asher.haiwu.ai.support;

import java.util.List;
import java.util.Set;

/**
 * AI 域常量表（API接口文档.md §1.7 / §4.4）。
 *
 * <p><b>为什么九体质常量在这里再写一份</b>：{@code haiwu-ai} 不依赖 {@code haiwu-health}（§5.2 的
 * 调用矩阵只允许经 {@code HealthClient} 走内部接口），所以不能 import health 的
 * {@code HealthConstants}。九体质是**跨服务的协议常量**，两边必须逐字一致——以本文档 §1.7 为唯一
 * 定义处，两份代码都不得自行增删或重排。
 *
 * <p><b>顺序不可改</b>：前端雷达图顶点与 {@code TONGUE_ANALYSIS.constitution_scores} 一一对应
 * （数据库设计 v1.5:249）。这里既是量表 {@code constitutionOrder} 的镜像，也是写库顺序的锚点。
 */
public final class AiConstants {

    private AiConstants() {
    }

    // ---------------- 九体质 ----------------

    /** 固定顺序：气虚、痰湿、阳虚、平和、湿热、气郁、阴虚、血瘀、特禀（§1.7）。 */
    public static final List<String> CONSTITUTIONS = List.of(
        "气虚质", "痰湿质", "阳虚质", "平和质", "湿热质", "气郁质", "阴虚质", "血瘀质", "特禀质");

    public static final String CONSTITUTION_PEACEFUL = "平和质";

    public static final Set<String> CONSTITUTION_SET = Set.copyOf(CONSTITUTIONS);

    // ---------------- 舌象记录状态机 ----------------

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_ANALYZING = "analyzing";
    public static final String STATUS_ANALYZED = "analyzed";
    public static final String STATUS_FAILED = "failed";

    /** 四步进度：0 待开始 / 25 已受理 / 50 算分完成 / 75 结果组装完成 / 100 落库完成。 */
    public static final int PROGRESS_PENDING = 0;
    public static final int PROGRESS_ACCEPTED = 25;
    public static final int PROGRESS_SCORED = 50;
    public static final int PROGRESS_ASSEMBLED = 75;
    public static final int PROGRESS_DONE = 100;

    /** v1.5 无图像识别，失败只可能来自判定管线本身（§4.4.1）。 */
    public static final String FAIL_ENGINE_ERROR = "engine_error";

    /** 重试上限：{@code failed} 且 {@code retryCount < 3} 才可再次执行（§4.4.2）。 */
    public static final int MAX_RETRY = 3;

    /** 采集方式白名单（DB CHECK）。 */
    public static final String CAPTURE_SOURCE_CAMERA = "camera";
    public static final String CAPTURE_SOURCE_UPLOAD = "upload";
    public static final Set<String> CAPTURE_SOURCES = Set.of(CAPTURE_SOURCE_CAMERA, CAPTURE_SOURCE_UPLOAD);

    /** R12：v1.5 不落真实图片，{@code image_file_id} 恒 0（序列化为字符串 {@code "0"}）。 */
    public static final long NO_IMAGE_FILE_ID = 0L;

    /** 客户端轮询建议间隔（§4.4.2 响应里的 {@code pollAfterMs}）。 */
    public static final int POLL_AFTER_MS = 800;

    // ---------------- 判定引擎标识 ----------------

    /** 判定引擎标识；与量表 version 一起承载「用的是哪一版量表」（§4.4.2，不另加列）。 */
    public static final String ENGINE_CODE_QUESTIONNAIRE = "questionnaire";

    /** 回写 {@code HEALTH_PROFILE.constitution_source} 的取值（白名单 tongue/questionnaire/doctor）。 */
    public static final String CONSTITUTION_SOURCE_QUESTIONNAIRE = "questionnaire";

    // ---------------- 字段长度（与 DB 列对齐） ----------------

    public static final int DEVICE_INFO_MAX_LENGTH = 128;
    public static final int FAIL_REASON_MAX_LENGTH = 255;
    public static final int SYNDROME_MAX_LENGTH = 64;
    public static final int SUGGESTION_MAX_LENGTH = 512;
}
