/**
 * 商城页面的**前端持有**数据结构（不是接口契约类型）。
 *
 * 接口返回的 VO 一律在 `shop-api.ts`；这里只剩服务端没有表、也不会有的两块：
 * Banner 位（§7 #15 无 `BANNER` 表）与首页快捷入口文案（后端只下发入口 key）。
 *
 * P2 清理：原先还残留 `Product`/`CategoryNode`/`CartLine`/`SkuValue`/`SkuGroup`/`Review`/
 * `ProductDetailInfo`/`BrandShop` 八个 mock 时代类型，它们已被 `shop-api.ts` 的
 * `ProductCardVO`/`CategoryVO`/`CartLineVO`/`ProductDetailVO`/`ShopVO` 完整取代，
 * 全仓库零引用。留着只会让下一个人误以为还有两条数据通路。
 *
 * 体质套组不再是前端数据：`constitution-kit` 由后端返回（当前恒空），前端只渲染返回结果。
 */
export interface Banner {
  id: string;
  title: string;
  body: string;
  action: string;
  image: string;
  imageAlt: string;
}
