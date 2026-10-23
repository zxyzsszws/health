package com.asher.haiwu.user.support;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 客户端 IP 解析，用于验证码的 IP 频率限制（API接口文档.md §2.5「同 IP ≤10 条/小时」）。
 *
 * <p>取 {@code X-Forwarded-For} 首段：请求经网关转发，直连地址永远是网关。该值**不可信**
 * （客户端可自带头），所以它只用来做发送频次的粗粒度限制，不当授权依据、不落业务表。
 */
public final class ClientIpSupport {

    private static final String X_FORWARDED_FOR = "X-Forwarded-For";
    private static final String X_REAL_IP = "X-Real-IP";
    private static final int MAX_LENGTH = 64;

    private ClientIpSupport() {
    }

    public static String resolve(HttpServletRequest request) {
        String forwarded = request.getHeader(X_FORWARDED_FOR);
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            String first = comma < 0 ? forwarded : forwarded.substring(0, comma);
            return truncate(first.trim());
        }
        String real = request.getHeader(X_REAL_IP);
        if (real != null && !real.isBlank()) {
            return truncate(real.trim());
        }
        return truncate(request.getRemoteAddr());
    }

    /** 与 Redis 键 {@code verify:ip:{ip}} 及原 {@code send_ip varchar(64)} 同宽；截断只防伪造的超长头。 */
    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= MAX_LENGTH ? value : value.substring(0, MAX_LENGTH);
    }
}
