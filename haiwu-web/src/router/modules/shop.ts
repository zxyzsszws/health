import type { RouteRecordRaw } from 'vue-router'

const shop: RouteRecordRaw[] = [
  {
    path: '/shop',
    name: 'shop-home',
    component: () => import('@/views/shop/ShopHomeView.vue'),
    meta: { title: '调养商城', nav: 'shop' },
  },
  {
    path: '/shop/product/:id',
    name: 'product-detail',
    component: () => import('@/views/shop/ProductDetailView.vue'),
    meta: { title: '商品详情', nav: 'shop' },
  },
]

export default shop
