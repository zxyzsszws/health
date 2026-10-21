import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/ai/tongue',
    name: 'ai-tongue',
    component: () => import('@/views/ai/TongueDiagnosis.vue'),
    meta: { nav: 'ai', title: 'AI 舌诊' },
  },
  {
    path: '/ai/report/:id',
    name: 'ai-report',
    component: () => import('@/views/ai/TongueReport.vue'),
    meta: { nav: 'ai', title: '舌诊报告' },
  },
] as RouteRecordRaw[];
