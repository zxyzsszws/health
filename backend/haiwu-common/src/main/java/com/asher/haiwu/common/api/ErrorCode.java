package com.asher.haiwu.common.api;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 统一错误码，全量码表见 docs/API接口文档.md §6.2。
 *
 * <p>编码规则：4 位数字，[域][模块 2 位][序号]。千位 1 用户与鉴权、2 商城、3 健康、4 社区、5 AI、8 能力门禁。
 * 业务码一律走 HTTP 200（R1），语义全在 body.code。
 *
 * <p>{@code 4221} / {@code 8201} / {@code 8202} 的码值被数据库设计文档与 v2 文档外部引用，永久冻结，只能改文案。
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // ---------- 通用 ----------
    SUCCESS(0, "ok"),
    BAD_REQUEST(400, "请求参数错误"),
    /** 网关缺头/坏头；401 之外一律用 11xx 细分 */
    UNAUTHORIZED(401, "未登录或令牌已失效"),
    FORBIDDEN(403, "无权访问该资源"),
    /** 仅路径不存在；资源级不存在用各域码 */
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "当前状态不允许该操作"),
    /**
     * P5 Sentinel 限流/熔断命中。R1 把 429 归为「网关与基础设施故障」，所以这条**是**真实
     * HTTP 429（与 401/403 同类），body 里再带同一数字的 code，前端按 R2 展示 traceId 供排障。
     */
    TOO_MANY_REQUESTS(429, "请求过于频繁，请稍后再试"),
    INTERNAL_ERROR(500, "服务器内部错误"),

    // ---------- 1 用户与鉴权域：10 验证码 ----------
    CAPTCHA_EXPIRED(1001, "验证码已过期"),
    CAPTCHA_MISMATCH(1002, "验证码错误"),
    CAPTCHA_ATTEMPTS_EXCEEDED(1003, "验证码尝试次数已达上限，请重新获取"),
    CAPTCHA_TOO_FREQUENT(1004, "获取验证码过于频繁，请稍后再试"),
    CAPTCHA_SCENE_NOT_ENABLED(1005, "该验证场景本期未开通"),

    // ---------- 1 用户与鉴权域：11 令牌与会话 ----------
    ACCOUNT_DISABLED(1102, "账号已被禁用"),
    REFRESH_TOKEN_REVOKED(1103, "登录状态已失效，请重新登录"),
    REFRESH_TOKEN_EXPIRED(1104, "登录已过期，请重新登录"),
    TOKEN_TYPE_MISMATCH(1105, "令牌类型不匹配"),

    // ---------- 1 用户与鉴权域：12 资料 ----------
    NICKNAME_INVALID(1202, "昵称长度需为 1–20 字"),
    GENDER_INVALID(1203, "性别取值非法"),

    // ---------- 1 用户与鉴权域：13 地址 ----------
    ADDRESS_LIMIT_EXCEEDED(1301, "收货地址已达上限（20）"),
    ADDRESS_DEFAULT_CONFLICT(1302, "默认地址设置冲突，请重试"),
    ADDRESS_RECEIVER_INVALID(1303, "收货人姓名需为 1–20 字"),
    ADDRESS_PHONE_INVALID(1304, "手机号格式不正确"),
    ADDRESS_DETAIL_INVALID(1305, "详细地址需为 5–255 字"),
    ADDRESS_REGION_INVALID(1306, "请选择到区县级行政区"),
    ADDRESS_NOT_OWNER(1307, "地址不存在或不属于当前用户"),

    // ---------- 2 商城域：20 商品/SKU/购物车 ----------
    PRODUCT_NOT_FOUND(2001, "商品不存在"),
    PRODUCT_OFF_SALE(2002, "商品已下架"),
    SKU_NOT_FOUND(2003, "规格不存在"),
    SKU_OFF_SALE(2004, "该规格已下架"),
    STOCK_INSUFFICIENT(2005, "库存不足，请减少数量"),
    CART_LINE_LIMIT_EXCEEDED(2006, "购物车最多 50 件商品"),
    QUANTITY_INVALID(2008, "数量需在 1–999 之间"),
    AMOUNT_MISMATCH(2009, "价格已变动，请确认后重新提交"),

    // ---------- 2 商城域：21 订单与支付 ----------
    ORDER_NOT_FOUND(2101, "订单不存在"),
    ORDER_STATE_CONFLICT(2102, "当前订单状态不允许该操作"),
    ORDER_NOT_OWNER(2103, "无权操作该订单"),
    ORDER_CLOSED_BY_TIMEOUT(2104, "订单已超时关闭"),
    PAYMENT_REPEAT_CONFLICT(2105, "支付结果与订单金额不一致"),
    INVOICE_PARAMS_INVALID(2107, "企业发票需填写抬头与税号"),
    ORDER_REMARK_TOO_LONG(2109, "备注最多 60 字"),

    // ---------- 3 健康域：30 档案 ----------
    PROFILE_NOT_FOUND(3001, "健康档案不存在"),
    PROFILE_FIELD_INVALID(3002, "档案字段校验未通过"),

    // ---------- 3 健康域：31 体征 ----------
    VITAL_TYPE_INVALID(3101, "体征类型非法"),
    VITAL_VALUE2_INVALID(3102, "仅血压可填第二值"),
    VITAL_MEASURED_AT_INVALID(3103, "测量时间不能晚于当前时间"),

    // ---------- 3 健康域：32 体检报告 ----------
    REPORT_NOT_FOUND(3201, "体检报告不存在"),
    REPORT_NO_DUPLICATED(3202, "报告编号已存在"),
    REPORT_ITEM_INCOMPLETE(3203, "指标项缺少名称/简称/结果"),

    // ---------- 3 健康域：33 调理方案 ----------
    CARE_PLAN_GROUP_CODE_INVALID(3302, "建议分组编码非法"),
    CARE_PLAN_TOO_LARGE(3303, "调理方案条目过多（上限 40）"),
    CARE_PLAN_ACTIVE_CONFLICT(3304, "该档案已有一份进行中的方案"),

    // ---------- 4 社区域：40 发帖 ----------
    POST_NOT_FOUND(4001, "内容不存在或已删除"),
    TOPIC_INVALID(4002, "话题不存在或已停用"),
    POST_TITLE_INVALID(4003, "标题需为 6–40 字"),
    POST_CONTENT_INVALID(4004, "正文需为 20–1000 字"),
    POST_TAG_INVALID(4005, "标签最多 5 个、单个不超 8 字"),
    POST_DISCLOSE_REQUIRED(4006, "请确认内容披露声明后再发布"),
    POST_RELATED_PRODUCT_LIMIT(4007, "关联商品最多 3 件"),
    POST_NOT_AUTHOR(4008, "只能操作自己发布的内容"),

    // ---------- 4 社区域：41 评论 ----------
    COMMENT_TOO_LONG(4102, "评论最多 300 字"),
    COMMENT_NESTING_TOO_DEEP(4103, "评论最多两层"),
    ANSWER_ALREADY_ACCEPTED(4104, "该提问已采纳过其他回答"),
    EXPERT_ROLE_REQUIRED(4105, "需要认证专家身份"),
    EXPERT_ANSWER_TYPE_MISMATCH(4106, "专家解答只能发布在提问下"),

    // ---------- 4 社区域：42 内容审核 ----------
    /** 码值冻结：数据库设计v1.5.md:621 等外部文档已引用 */
    SENSITIVE_WORD_REJECTED(4221, "内容包含违规表述，请修改后重试"),
    /** v1.5 不产生该码（§4.5.3 降级为 4221），保留占位 */
    CONTENT_PENDING_REVIEW(4222, "内容已提交，人工复核通过后展示"),

    // ---------- 5 AI 域：50 舌象与体质分析 ----------
    ANALYSIS_NOT_FOUND(5001, "分析记录不存在"),
    ANALYSIS_ALREADY_DONE(5002, "该记录已完成分析"),
    QUESTIONNAIRE_VERSION_STALE(5004, "自评问卷已更新，请刷新后重填"),
    ANALYSIS_IN_PROGRESS(5005, "分析进行中，请稍候"),

    // ---------- 82 能力门禁段，语义统一为「能力本期未开通」 ----------
    /** 码值冻结 */
    AFTER_SALE_NOT_ENABLED(8201, "售后能力本期未开通"),
    /** 码值冻结 */
    FOLLOW_NOT_ENABLED(8202, "关注能力本期未开通"),
    COUPON_NOT_ENABLED(8203, "优惠券能力本期未开通"),
    PROMOTION_NOT_ENABLED(8204, "营销活动本期未开通"),
    CHECKIN_NOT_ENABLED(8205, "每日签到本期未开通"),
    DATA_SOURCE_NOT_ENABLED(8206, "智能设备数据源本期未开通"),
    SMS_GATEWAY_NOT_ENABLED(8207, "短信网关本期未开通"),
    REVIEW_NOT_ENABLED(8208, "商品评价本期未开通"),
    POPULATION_STATS_NOT_ENABLED(8209, "体质人群分布统计本期未开通"),
    IMAGE_RECOGNITION_NOT_ENABLED(8210, "舌象图像识别本期未开通"),
    REVIEW_QUEUE_NOT_ENABLED(8211, "运营人工审核队列本期未开通"),
    REPORT_PARSE_NOT_ENABLED(8212, "体检报告解析本期未开通"),
    FILE_SERVICE_NOT_ENABLED(8213, "媒体上传与文件服务本期未开通"),
    ACCOUNT_SCENE_NOT_ENABLED(8214, "改绑手机、重置密码、注销申请本期未开通"),
    REAL_PAYMENT_NOT_ENABLED(8215, "真实支付渠道本期未开通"),
    NOTIFICATION_NOT_ENABLED(8216, "站内消息与通知中心本期未开通"),
    INVOICE_PROGRESS_NOT_ENABLED(8217, "开票进度查询本期未开通"),
    LIVE_TRACKING_NOT_ENABLED(8218, "物流实时轨迹本期未开通"),
    POINT_LEDGER_NOT_ENABLED(8219, "积分流水明细页本期未开通"),
    FOLLOWUP_NOT_ENABLED(8220, "随访提醒本期未开通");

    private final int code;
    private final String message;
}