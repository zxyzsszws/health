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
