package com.asher.haiwu.web.auth;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.List;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 校验 {@link RequiresPermission} 声明的权限编码，放在 {@link UserContextInterceptor} **之后**
 * （它必须先跑，权限判定才有角色可读）。
 *
 * <p>三条设计取舍：
 * <ol>
 *   <li><b>拦截器而不是 Spring Security</b>：本工程没有任何 security starter，为一个注解引入整套
 *       过滤器链与自动配置不划算；{@code HandlerInterceptor} 与既有 {@code UserContextInterceptor}
 *       同源，行为可预期。</li>
 *   <li><b>fail-closed</b>：角色为空、注解编码不在目录里、任何解析异常，一律拒绝。权限判定没有
 *       「查不到就放过」的合理情形——这与 {@code UserStatusCache} 的 fail-open 不同，那边放过只是
 *       少挡一个已禁用账号，这里放过是越权。</li>
 *   <li><b>方法优先于类</b>：类上写 {@code @RequiresPermission} 表示整类统一门槛，方法上再写一条
 *       即为该方法的精确门槛（对齐 Spring Security 的方法级覆盖类级）。</li>
 * </ol>
 *
 * <p>{@code /internal/v1/**} 直接跳过：内部接口的身份是 {@code X-Internal-Token}（§5.1），
 * 没有 {@code X-User-Roles}，用用户权限去卡它只会把服务间调用全部打成 403。
 */
public class PermissionInterceptor implements HandlerInterceptor {

    private static final String INTERNAL_PATH_PREFIX = "/internal/v1/";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        if (isInternal(request)) {
            return true;
        }
        RequiresPermission required = resolve(handlerMethod);
        if (required == null) {
            // 未声明 = 只要求登录态，登录态由业务方法里的 requireUserId() 保证
            return true;
        }
        List<String> roles = UserContextInterceptor.current().getRoles();
        boolean granted = Arrays.stream(required.value())
            .anyMatch(permission -> PermissionCatalog.grants(roles, permission));
        if (!granted) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        return true;
    }

    private static RequiresPermission resolve(HandlerMethod handlerMethod) {
        RequiresPermission onMethod = AnnotatedElementUtils.findMergedAnnotation(
            handlerMethod.getMethod(), RequiresPermission.class);
        return onMethod != null
            ? onMethod
            : AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequiresPermission.class);
    }

    private static boolean isInternal(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        return path.startsWith(INTERNAL_PATH_PREFIX);
    }
}
