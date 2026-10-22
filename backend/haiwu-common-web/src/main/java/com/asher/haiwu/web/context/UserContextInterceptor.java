package com.asher.haiwu.web.context;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * 把 {@code X-User-Id} 等网关注入的头装进 request scope，生命周期由容器管理。
 *
 * <p>内部接口（{@code /internal/v1/**}）也走同一个拦截器，但那些路径不读 UserContext，
 * 操作对象由调用方显式传 {@code userId}（§5.1）。
 */
public class UserContextInterceptor implements HandlerInterceptor {

    public static final String ATTRIBUTE_KEY = "com.asher.haiwu.web.context.UserContext";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        RequestAttributes attributes = RequestContextHolder.currentRequestAttributes();
        attributes.setAttribute(ATTRIBUTE_KEY, UserContext.of(
            request.getHeader(UserContext.HEADER_USER_ID),
            request.getHeader(UserContext.HEADER_NICKNAME),
            request.getHeader(UserContext.HEADER_LEVEL_CODE),
            request.getHeader(UserContext.HEADER_ROLES)), RequestAttributes.SCOPE_REQUEST);
        return true;
    }

    /** 取当前请求的上下文；不在请求线程里或未装配时返回 {@code null}。 */
    public static UserContext currentOrNull() {
        RequestAttributes attributes;
        try {
            attributes = RequestContextHolder.currentRequestAttributes();
        } catch (IllegalStateException noRequestBound) {
            return null;
        }
        Object value = attributes.getAttribute(ATTRIBUTE_KEY, RequestAttributes.SCOPE_REQUEST);
        return value instanceof UserContext context ? context : null;
    }

    /** 取当前请求的上下文；缺失即 {@code 401}（返回 EMPTY，其 requireUserId 抛错）。 */
    public static UserContext current() {
        UserContext context = currentOrNull();
        return context == null ? UserContext.EMPTY : context;
    }
}