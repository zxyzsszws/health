import type { RouteRecordRaw } from 'vue-router';

/**
 * 健康专区（`/health/*`）。
 *
 * <p>父级 `HealthShell` 提供左侧子导航，子路由各自独立可直达：
 * 概览 / 档案 / 体征 / 报告 / 方案 / 体质自评。
 * 原来 `/ai/tongue`、`/ai/report/:id`、`/health/report/:id` 三个平级入口全部并进来，
 * 旧路径改由 `router/index.ts` 里的 redirect 兜住。
 */
export default [
  {
    path: '/health',
    component: () => import('@/views/health/HealthShell.vue'),
    meta: { auth: true, nav: 'health', title: '健康管理' },
    children: [
      {
        path: '',
        name: 'health-overview',
        component: () => import('@/views/health/HealthOverview.vue'),
        meta: { auth: true, nav: 'health', title: '健康概览' },
      },
      {
        path: 'profile',
        name: 'health-profile',
        component: () => import('@/views/health/HealthProfilePage.vue'),
        meta: { auth: true, nav: 'health', title: '健康档案' },
      },
      {
        path: 'vitals',
        name: 'health-vitals',
        component: () => import('@/views/health/VitalsPage.vue'),
        meta: { auth: true, nav: 'health', title: '体征记录' },
      },
      {
        path: 'reports',
        name: 'health-reports',
        component: () => import('@/views/health/ReportsPage.vue'),
        meta: { auth: true, nav: 'health', title: '体检报告' },
      },
      {
        path: 'reports/:id',
        name: 'health-report',
        component: () => import('@/views/health/ExamReport.vue'),
        meta: { auth: true, nav: 'health', title: '报告详情' },
      },
      {
        path: 'plan',
        name: 'health-plan',
        component: () => import('@/views/health/PlanPage.vue'),
        meta: { auth: true, nav: 'health', title: '调理方案' },
      },
      {
        path: 'assessment',
        name: 'health-assessment',
        component: () => import('@/views/ai/TongueDiagnosis.vue'),
        meta: { auth: true, nav: 'health', title: '体质自评' },
      },
      {
        path: 'assessment/:id',
        name: 'health-assessment-report',
        component: () => import('@/views/ai/TongueReport.vue'),
        meta: { auth: true, nav: 'health', title: '体质报告' },
      },
    ],
  },
] as RouteRecordRaw[];
