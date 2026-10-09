import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/health',
    name: 'health-profile',
    component: () => import('@/views/health/HealthProfile.vue'),
    meta: { nav: 'health', title: '健康档案' },
  },
] as RouteRecordRaw[];
