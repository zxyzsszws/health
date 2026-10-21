import type { RouteRecordRaw } from 'vue-router'

const ai: RouteRecordRaw[] = [
  {
    path: '/ai/tongue',
    name: 'tongue-capture',
    component: () => import('@/views/ai/TongueCaptureView.vue'),
    meta: { title: 'AI 舌诊', nav: 'ai' },
  },
  {
    path: '/ai/tongue/report/:id',
    name: 'tongue-report',
    component: () => import('@/views/ai/TongueReportView.vue'),
    meta: { title: '舌诊报告', nav: 'ai' },
  },
]

export default ai
