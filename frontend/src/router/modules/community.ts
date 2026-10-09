import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/community',
    name: 'community',
    component: () => import('@/views/community/CommunityFeed.vue'),
    meta: { nav: 'community', title: '养生社区' },
  },
] as RouteRecordRaw[];
