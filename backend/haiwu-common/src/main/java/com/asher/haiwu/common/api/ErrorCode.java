package com.asher.haiwu.common.api;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 统一错误码。业务码 4221 / 8201 / 8202 的语义由数据库设计文档的枚举与降级清单锁定，
 * 完整码表在 API接口文档.md 定稿后扩充。
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    SUCCESS(0, "ok"),
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未登录或令牌已失效"),
    FORBIDDEN(403, "无权访问该资源"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "当前状态不允许该操作"),
    INTERNAL_ERROR(500, "服务器内部错误"),
    SENSITIVE_WORD_REJECTED(4221, "内容命中敏感词，需人工审核"),
    AFTER_SALE_NOT_ENABLED(8201, "售后能力本期未开通"),
    FOLLOW_NOT_ENABLED(8202, "关注能力本期未开通");

    private final int code;
    private final String message;
}
