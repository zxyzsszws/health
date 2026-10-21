import type { RouteRecordRaw } from 'vue-router'

const health: RouteRecordRaw[] = [
  {
    path: '/health',
    name: 'health-profile',
    component: () => import('@/views/health/HealthProfileView.vue'),
    meta: { title: '健康档案', nav: 'health' },
  },
]

export default health
