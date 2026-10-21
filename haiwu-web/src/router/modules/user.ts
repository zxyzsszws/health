import type { RouteRecordRaw } from 'vue-router'

const user: RouteRecordRaw[] = [
  {
    path: '/user',
    name: 'user-center',
    component: () => import('@/views/user/UserCenterView.vue'),
    meta: { title: '我的海屋', nav: 'user' },
  },
]

export default user
