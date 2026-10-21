import { createRouter, createWebHistory } from 'vue-router';
import shop from './modules/shop';
import cart from './modules/cart';
import user from './modules/user';
import health from './modules/health';
import ai from './modules/ai';
import community from './modules/community';
import { useUserStore } from '@/stores/user';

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

router.beforeEach((to) => {
  const user = useUserStore();
  if (to.matched.some((r) => r.meta.auth) && !user.loggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } };
  }
  return true;
});

export default router;
