import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/user',
    component: () => import('@/views/user/UserCenter.vue'),
    meta: { nav: 'user', auth: true, title: '个人中心' },
    children: [
      {
        path: '',
        name: 'user-overview',
        component: () => import('@/views/user/UserOverview.vue'),
        meta: { nav: 'user', auth: true, title: '账户总览' },
      },
      {
        path: 'orders',
        name: 'user-orders',
        component: () => import('@/views/user/UserOrders.vue'),
        meta: { nav: 'user', auth: true, title: '我的订单' },
      },
      {
        path: 'orders/:id',
        name: 'user-order-detail',
        component: () => import('@/views/user/OrderDetail.vue'),
        meta: { nav: 'user', auth: true, title: '订单详情' },
      },
      {
        path: 'favorites',
        name: 'user-favorites',
        component: () => import('@/views/user/UserFavorites.vue'),
        meta: { nav: 'user', auth: true, title: '我的收藏' },
      },
      {
        path: 'addresses',
        name: 'user-addresses',
        component: () => import('@/views/user/UserAddresses.vue'),
        meta: { nav: 'user', auth: true, title: '地址管理' },
      },
    ],
  },
] as RouteRecordRaw[];
