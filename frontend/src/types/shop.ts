/**
 * 商城页面的**前端持有**数据结构（不是接口契约类型）。
 *
 * 接口返回的 VO 一律在 `shop-api.ts`；这里只剩三类服务端没有表、也永远不会有表的东西：
 * Banner 位（§7 #15 无 `BANNER` 表）、首页快捷入口（§7 #12 无套组表）、体质测试套组。
 *
 * P2 清理：原先还残留 `Product`/`CategoryNode`/`CartLine`/`SkuValue`/`SkuGroup`/`Review`/
 * `ProductDetailInfo`/`BrandShop` 八个 mock 时代类型，它们已被 `shop-api.ts` 的
 * `ProductCardVO`/`CategoryVO`/`CartLineVO`/`ProductDetailVO`/`ShopVO` 完整取代，
 * 全仓库零引用。留着只会让下一个人误以为还有两条数据通路。
 */
export interface Banner {
  id: string;
  title: string;
  body: string;
  action: string;
  image: string;
  imageAlt: string;
}
