import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/ai/tongue',
    name: 'ai-tongue',
    component: () => import('@/views/ai/TongueDiagnosis.vue'),
    meta: { nav: 'ai', title: 'AI 舌诊' },
  },
] as RouteRecordRaw[];
