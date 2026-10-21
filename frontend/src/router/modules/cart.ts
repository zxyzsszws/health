import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/cart',
    name: 'cart',
    component: () => import('@/views/order/CartPage.vue'),
    meta: { nav: 'cart', title: '购物车' },
  },
  {
    path: '/checkout',
    name: 'checkout',
    component: () => import('@/views/order/Checkout.vue'),
    meta: { nav: 'cart', auth: true, title: '确认订单' },
  },
  {
    path: '/order/success',
    name: 'order-success',
    component: () => import('@/views/order/OrderSuccess.vue'),
    meta: { nav: 'cart', auth: true, title: '下单成功' },
  },
] as RouteRecordRaw[];
