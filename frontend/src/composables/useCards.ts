import { ref, watch } from 'vue';
import type { Ref } from 'vue';
import { allProductCards, findCard } from '@/api/catalog';
import type { ProductCardVO } from '@/types/shop-api';

/**
 * 把「商品 id 列表」解析成真实卡片。
 *
 * 这些页面（舌诊推荐、体质报告、健康档案、体检报告、社区帖子、收藏）的选品逻辑本身是
 * 前端本地的（§8.2 未要求迁移），但卡片展示必须用后端下发的 `ProductCardVO`——
 * 否则「加入购物车」拿不到 `skuId`。所以只替换**数据来源**，不动选品规则。
 */
export function useCards(ids: Ref<string[]>) {
  const cards = ref<ProductCardVO[]>([]);
  const loading = ref(true);

  async function resolve() {
    loading.value = true;
    try {
      await allProductCards();
      cards.value = ids.value
        .map((id) => findCard(id))
        .filter((c): c is ProductCardVO => Boolean(c));
    } catch {
      cards.value = [];
    } finally {
      loading.value = false;
    }
  }

  watch(ids, resolve, { immediate: true });

  return { cards, loading };
}
