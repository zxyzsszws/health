import type { RouteRecordRaw } from 'vue-router'

const community: RouteRecordRaw[] = [
  {
    path: '/community',
    name: 'community',
    component: () => import('@/views/community/CommunityView.vue'),
    meta: { title: '调养社区', nav: 'community' },
  },
]

export default community
