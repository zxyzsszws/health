import type { RouteRecordRaw } from 'vue-router';

export default [
  {
    path: '/shop',
    name: 'shop-home',
    component: () => import('@/views/shop/ShopHome.vue'),
    meta: { nav: 'shop', title: '商城首页' },
  },
  {
    path: '/shop/list',
    name: 'shop-list',
    component: () => import('@/views/shop/ProductList.vue'),
    meta: { nav: 'list', title: '全部商品' },
  },
] as RouteRecordRaw[];
