import { createRouter, createWebHistory } from 'vue-router'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import ai from './modules/ai'
import community from './modules/community'
import health from './modules/health'
import shop from './modules/shop'
import user from './modules/user'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: DefaultLayout,
      children: [
        {
          path: '',
          name: 'home',
          component: () => import('@/views/dashboard/HomeView.vue'),
          meta: { title: '调养台', nav: 'home' },
        },
        ...health,
        ...ai,
        ...shop,
        ...community,
        ...user,
      ],
    },
  ],
})

router.afterEach((to) => {
  const title = to.meta.title as string | undefined
  document.title = title ? `${title} · 海屋筹` : '海屋筹'
})

export default router
