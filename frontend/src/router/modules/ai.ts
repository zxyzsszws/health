import type { RouteRecordRaw } from 'vue-router';

/**
 * 旧路径兼容。
 *
 * <p>体质自评已并入 `/health/assessment`，这里只保留重定向，不再指向视图文件——
 * 旧书签、页脚历史链接、社区里的老地址都不会 404。
 */
export default [
  { path: '/ai/tongue', redirect: '/health/assessment' },
  { path: '/ai/report/:id', redirect: (to) => `/health/assessment/${to.params.id}` },
] as RouteRecordRaw[];
