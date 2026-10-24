import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/ai/tongue',
    name: 'ai-tongue',
    component: () => import('@/views/ai/TongueDiagnosis.vue'),
    meta: { auth: true, nav: 'ai', title: 'AI 舌诊 · 体质自评' },
  },
  {
    path: '/ai/report/:id',
    name: 'ai-report',
    component: () => import('@/views/ai/TongueReport.vue'),
    meta: { auth: true, nav: 'ai', title: '舌诊报告' },
  },
] as RouteRecordRaw[];
