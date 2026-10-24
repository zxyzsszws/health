/**
 * 路由 `meta` 的类型扩展（API接口文档.md §2.7 / 数据库设计v1.5 §「权限」）。
 *
 * v1.5 文档一直写着「前端动态菜单本期用路由 `meta.roles` 过滤」，但代码里此前既没有
 * `meta.roles` 也没有这份类型声明。这里把契约补上，守卫才可能在编译期就发现写错的角色名。
 *
 * `roles` 与 `permissions` 都是**任一满足**，与后端 `@RequiresPermission` 的多值语义一致。
 */
import 'vue-router';

declare module 'vue-router' {
  interface RouteMeta {
    /** 顶部导航归属（DefaultLayout 高亮用） */
    nav?: string;
    /** 需要登录态；未登录跳 /login?redirect= */
    auth?: boolean;
    /** 页面标题 */
    title?: string;
    /**
     * 允许访问的角色编码；**任一满足**即可。缺省 = 不限角色（只受 `auth` 约束）。
     * 取值：USER / EXPERT / OPERATION / ADMIN。
     */
    roles?: string[];
    /**
     * 允许访问的权限编码（`<模块>:<资源>:<动作>`）；**任一满足**即可。
     * 与 `roles` 同时存在时两者都要满足——`roles` 表达「是不是这类人」，
     * `permissions` 表达「有没有这项能力」，混用容易读不懂，优先只用 `roles`。
     */
    permissions?: string[];
  }
}
