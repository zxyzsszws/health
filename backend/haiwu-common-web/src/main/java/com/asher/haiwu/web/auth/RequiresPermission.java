package com.asher.haiwu.web.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明访问该接口所需的权限编码，由 {@link PermissionInterceptor} 在请求进入控制器之前校验。
 *
 * <p>权限编码沿用 v2 文档 §2.2 的 {@code <模块>:<资源>:<动作>} 命名（如 {@code shop:order:view}），
 * 取值集合见 {@link PermissionCatalog}。**没有本注解的接口 = 只要求登录态**，权限模型是显式白名单，
 * 不是「默认全放行后逐条收紧」。
 *
 * <p>多个编码之间是**任一满足**（对齐 Spring Security 的 {@code hasAnyAuthority}）：一条路由
 * 允许被多种角色触达时不必写两条注解。缺角色一律 {@code 403}（fail-closed）。
 *
 * <p>校验结果按 §6.1 第 5 条（R1）返回 <b>HTTP 200 + {@code code 403}</b>：下游服务的业务失败
 * 一律 HTTP 200，真实 401/403 只出现在网关。
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {

    /** 任一满足即放行。 */
    String[] value();
}
