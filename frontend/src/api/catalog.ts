/**
 * 商品卡片目录的进程内缓存。
 *
 * 用途只有两个，都发生在「不在本轮改造范围内、但需要展示商品」的页面
 * （AI 舌诊推荐、体质报告、健康档案、体检报告、社区帖子详情、收藏页）：
 *
 * 1. 把原来 `findListing(skuCode)` 的 mock 查表换成真实卡片；
 * 2. 让这些页面上的「加入购物车」拿到真实的 `skuId`（mock 的商品 id 就是 `skuCode`）。
 *
 * 后端分页上限 50（§1.8），seed 只有 14 个商品，一次拉完即可。**不要**把它当作
 * 商品列表页的数据源——列表页必须走服务端分页与筛选（§4.2.1）。
 */
import { categoryTree, listProducts } from './shop-api';
import type { CategoryNodeVO, ProductCardVO } from '@/types/shop-api';

let cache: ProductCardVO[] = [];
let pending: Promise<ProductCardVO[]> | null = null;

let tree: CategoryNodeVO[] = [];
let treePending: Promise<CategoryNodeVO[]> | null = null;

export function cachedCards(): ProductCardVO[] {
  return cache;
}

/** 首次调用发请求，之后返回缓存；并发调用共用同一个 in-flight promise。 */
export function allProductCards(): Promise<ProductCardVO[]> {
  if (cache.length) return Promise.resolve(cache);
  if (!pending) {
    pending = listProducts({ page: 1, pageSize: 50 })
      .then((page) => {
        cache = page.records;
        return cache;
      })
      .finally(() => {
        pending = null;
      });
  }
  return pending;
}

/** 按商品 id 或 `skuCode` 查卡片——mock 时代的商品 id 与 seed 的 `sku_code` 同值，两者都认。 */
export function findCard(idOrSkuCode: string): ProductCardVO | undefined {
  return cache.find((c) => c.id === idOrSkuCode || c.skuCode === idOrSkuCode);
}

/** 分类树缓存（§4.2.4）。侧栏与列表页共用，一次会话只拉一次。 */
export function cachedCategories(): CategoryNodeVO[] {
  return tree;
}

export function allCategories(): Promise<CategoryNodeVO[]> {
  if (tree.length) return Promise.resolve(tree);
  if (!treePending) {
    treePending = categoryTree()
      .then((nodes) => {
        tree = nodes;
        return tree;
      })
      .finally(() => {
        treePending = null;
      });
  }
  return treePending;
}
