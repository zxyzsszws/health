import { createRouter, createWebHistory } from 'vue-router';
import shop from './modules/shop';
import health from './modules/health';
import ai from './modules/ai';
import community from './modules/community';

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/shop' },
    ...shop,
    ...health,
    ...ai,
    ...community,
    { path: '/:pathMatch(.*)*', redirect: '/shop' },
  ],
  scrollBehavior: () => ({ top: 0 }),
});

export default router;
