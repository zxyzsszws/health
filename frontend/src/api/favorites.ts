/**
 * 收藏占位（§7 #2 降级）。
 *
 * v1.5 **没有收藏表**：`POST /shop/favorite` 一律返回 `8208 收藏功能未开通`，
 * `GET /user/favorite` 也不存在。所以这里只剩一份前端本地的演示 id 列表，用来让
 * 「我的收藏」「最近常看」两块有内容可展示；卡片本身走后端真实商品（`useCards`）。
 *
 * id 写的是 **`skuCode`**（seed 里每个商品最低价 SKU 的编码），`findCard` 两种都认。
 * 后端收藏能力落地后，本文件应整体删除，改调真实接口。
 */
export const favProductIds = [
  'sku-chenpu',
  'sku-reishi',
  'sku-bp',
  'sku-suanzaoren',
  'sku-watch',
];
