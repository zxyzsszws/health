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
  {
    path: '/shop/brand/:id',
    name: 'shop-brand',
    component: () => import('@/views/shop/BrandStore.vue'),
    meta: { nav: 'list', title: '品牌店铺' },
  },
  {
    path: '/shop/product/:id',
    name: 'shop-product',
    component: () => import('@/views/shop/ProductDetail.vue'),
    meta: { nav: 'list', title: '商品详情' },
  },
  {
    path: '/shop/product/:id/reviews',
    name: 'shop-product-reviews',
    component: () => import('@/views/shop/ProductReviews.vue'),
    meta: { nav: 'list', title: '全部评价' },
  },
] as RouteRecordRaw[];
