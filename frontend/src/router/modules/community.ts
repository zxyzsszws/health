import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/community',
    name: 'community',
    component: () => import('@/views/community/CommunityFeed.vue'),
    meta: { nav: 'community', title: '养生社区' },
  },
  {
    path: '/community/compose',
    name: 'community-compose',
    component: () => import('@/views/community/PostCompose.vue'),
    meta: { nav: 'community', auth: true, title: '发布帖子' },
  },
  {
    path: '/community/post/:id',
    name: 'community-post',
    component: () => import('@/views/community/PostDetail.vue'),
    meta: { nav: 'community', title: '帖子详情' },
  },
] as RouteRecordRaw[];
