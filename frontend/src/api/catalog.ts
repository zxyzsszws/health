/**
 * 商品卡片目录的进程内缓存。
 *
 * 用于「选品规则在本地、但卡片必须是服务端数据」的页面
 * （体质自评推荐、体质报告、健康档案、体检报告、社区帖子详情、收藏页）：
 * 这些页面需要把一批商品 id 解析成 `ProductCardVO`，并且「加入购物车」要拿到真实 `skuId`。
 *
 * 后端分页上限 50（§1.8），当前在售商品数量有限，一次拉完即可。**不要**把它当作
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

/** 按商品 id 或 `skuCode` 查卡片：历史链接与订单行里两种标识都可能出现，两者都认。 */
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
