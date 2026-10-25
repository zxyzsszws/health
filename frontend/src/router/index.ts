import { createRouter, createWebHistory } from 'vue-router';
import shop from './modules/shop';
import cart from './modules/cart';
import user from './modules/user';
import health from './modules/health';
import ai from './modules/ai';
import community from './modules/community';
import { useUserStore } from '@/stores/user';
import { onSessionExpired } from '@/api/token';

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      component: () => import('@/layouts/BlankLayout.vue'),
      children: [
        {
          path: '',
          name: 'login',
          component: () => import('@/views/auth/LoginView.vue'),
          meta: { title: '登录' },
        },
      ],
    },
    {
      path: '/',
      component: () => import('@/layouts/DefaultLayout.vue'),
      children: [
        { path: '', redirect: '/shop' },
        ...shop,
        ...cart,
        ...user,
        ...health,
        ...ai,
        ...community,
        // 健康专区改版后的旧路径：报告从 /health/report/:id 迁到 /health/reports/:id
        { path: '/health/report/:id', redirect: (to) => `/health/reports/${to.params.id}` },
        {
          path: '/403',
          name: 'forbidden',
          component: () => import('@/views/auth/ForbiddenView.vue'),
          meta: { title: '无权访问' },
        },
        { path: '/:pathMatch(.*)*', redirect: '/shop' },
      ],
    },
  ],
  scrollBehavior: () => ({ top: 0 }),
});

router.beforeEach(async (to) => {
  const user = useUserStore();
  // 刷新页面后本地只剩令牌，先向 /auth/me 确认身份，避免误判为未登录
  await user.ensureHydrated();
  if (to.matched.some((r) => r.meta.auth) && !user.loggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } };
  }
  // 角色/权限门禁（§2.7）：取匹配链上最近一条声明了要求的记录。
  // 子路由不重复声明时继承父级，声明了则覆盖父级——与 vue-router 的 meta 合并顺序一致。
  const gate = [...to.matched].reverse().find((r) => r.meta.roles || r.meta.permissions);
  if (gate) {
    const roles = gate.meta.roles ?? [];
    const permissions = gate.meta.permissions ?? [];
    const roleOk = roles.length === 0 || user.hasRole(...roles);
    const permissionOk = permissions.length === 0 || user.hasPermission(...permissions);
    if (!roleOk || !permissionOk) {
      // 不回 404 也不跳首页：403 是「这类人不该来这里」，与「路径不存在」语义不同
      return { name: 'forbidden', query: { from: to.fullPath } };
    }
  }
  return true;
});

// 令牌彻底失效（1103/1104/1105 或续期失败）：留在当前页也没数据，统一回登录页
onSessionExpired(() => {
  const user = useUserStore();
  user.reset();
  const current = router.currentRoute.value;
  if (current.name === 'login') return;
  router.replace({ name: 'login', query: { redirect: current.fullPath } });
});

export default router;
