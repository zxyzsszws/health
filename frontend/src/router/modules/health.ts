import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/health',
    name: 'health-profile',
    component: () => import('@/views/health/HealthProfile.vue'),
    meta: { auth: true, nav: 'health', title: '健康档案' },
  },
  {
    path: '/health/report/:id',
    name: 'health-report',
    component: () => import('@/views/health/ExamReport.vue'),
    meta: { auth: true, nav: 'health', title: '报告详情' },
  },
] as RouteRecordRaw[];
