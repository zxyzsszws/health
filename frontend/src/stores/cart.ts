import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import type { CartLine, Product } from '@/types/shop';
import { findListing, findShop } from '@/api/shop';
import { useConfigStore } from '@/stores/config';

const seedLines = (): CartLine[] =>
  (
    [
      ['sku-chenpu', 1, '250g 罐装 · 足火（陈香）'],
      ['sku-footbath', 2, '30 袋 · 艾草生姜（温）'],
      ['sku-goji', 1, '268g 单罐 · 头茬大果'],
    ] as [string, number, string][]
  ).flatMap(([id, qty, specs]) => {
    const product = findListing(id);
    return product ? [{ product, qty, specs, selected: true }] : [];
  });

/**
 * 品牌 → 店铺 id 的过渡映射。
 *
 * §8.2 要求删除 `shopForProduct` 的字符串匹配，改由商品卡片的 `shopId`（§4.2.1）表达
 * 跨表关系。haiwu-shop 尚未实现，mock 商品没有该字段，因此这里保留一张显式映射表
 * 代替 `brandShops.find(s => s.name === brand)`——接入真实接口后整块删除。
 */
const SHOP_ID_BY_BRAND = new Map<string, string>([
  ['海屋严选', 'sh-haiwu'],
  ['维衡', 'sh-weiheng'],
  ['九艾堂', 'sh-jiuitang'],
  ['知微', 'sh-zhiwei'],
  ['宁元', 'sh-ningyuan'],
  ['云知记', 'sh-yunzhiji'],
  ['关药行', 'sh-guanyao'],
  ['花间集', 'sh-huajianji'],
  ['安神局', 'sh-anshenju'],
]);

function shopIdOf(product: Product): string {
  return product.shopId ?? SHOP_ID_BY_BRAND.get(product.brand) ?? 'sh-haiwu';
}

/**
 * 购物车。
 *
 * 与 API接口文档.md §8.2 的差异：
 * - **优惠券整块已删除**（v1.5 无券能力，8203），不再有 `couponId`/`applicableCoupons`/`discount`。
 * - `freeShipping` 的 199 硬编码删除，门槛改读 `sys-config/public` 的 `freeShippingThreshold`。
 * - 运费与应付的唯一定义方是 `POST /shop/order-main/preview`；haiwu-shop 未实现前，
 *   购物车仍需即时回显，故保留本地估算（门槛与基础运费均取自 SYS_CONFIG）。
 *   接入后应替换为 preview 的 `freightAmount`/`payAmount`。
 */
export const useCartStore = defineStore('cart', () => {
  const config = useConfigStore();
  const lines = ref<CartLine[]>(seedLines());
  const toast = ref('');

  const count = computed(() => lines.value.reduce((sum, l) => sum + l.qty, 0));
  const subtotal = computed(() => lines.value.reduce((sum, l) => sum + l.qty * l.product.price, 0));

  const selectedLines = computed(() => lines.value.filter((l) => l.selected));
  const selectedCount = computed(() => selectedLines.value.reduce((sum, l) => sum + l.qty, 0));
  const goodsTotal = computed(
    () => Math.round(selectedLines.value.reduce((sum, l) => sum + l.qty * l.product.price, 0) * 100) / 100
  );

  /** 包邮门槛唯一来源：`SYS_CONFIG.free_shipping_threshold`。 */
  const freeShippingThreshold = computed(() => config.freeShippingThreshold);
  const freeShipping = computed(
    () => goodsTotal.value > 0 && goodsTotal.value >= freeShippingThreshold.value
  );

  /** 本地估算运费，仅用于回显。 */
  const freight = computed(() => {
    if (!selectedLines.value.length) return 0;
    return goodsTotal.value >= freeShippingThreshold.value ? 0 : config.baseFreightAmount;
  });
  const payTotal = computed(() => Math.round((goodsTotal.value + freight.value) * 100) / 100);

  /** 按 `shopId` 分组；接入 `GET /shop/cart-item` 后直接用响应里的 `shopId`。 */
  const groups = computed(() => {
    const map = new Map<string, { shopId: string; shopName: string; tag: string; lines: CartLine[] }>();
    lines.value.forEach((l) => {
      const shopId = shopIdOf(l.product);
      if (!map.has(shopId)) {
        const shop = findShop(shopId);
        map.set(shopId, {
          shopId,
          shopName: shop?.display ?? '海屋严选',
          tag: shop?.tag ?? '自营',
          lines: [],
        });
      }
      map.get(shopId)!.lines.push(l);
    });
    return [...map.values()];
  });

  function add(product: Product, qty = 1, specs = '标准规格') {
    const hit = lines.value.find((l) => l.product.id === product.id);
    if (hit) {
      hit.qty = Math.min(hit.qty + qty, product.stock);
      hit.selected = true;
    } else {
      lines.value.push({ product, qty, specs, selected: true });
    }
    toast.value = `${product.name} 已加入购物车`;
    window.setTimeout(() => (toast.value = ''), 2200);
  }

  function setQty(id: string, qty: number) {
    const hit = lines.value.find((l) => l.product.id === id);
    if (!hit) return;
    hit.qty = Math.max(1, Math.min(qty, hit.product.stock));
  }

  function toggle(id: string, on?: boolean) {
    const hit = lines.value.find((l) => l.product.id === id);
    if (hit) hit.selected = on ?? !hit.selected;
  }

  function toggleShop(shopId: string, on?: boolean) {
    const shopLines = groups.value.find((g) => g.shopId === shopId)?.lines ?? [];
    const next = on ?? !shopLines.every((l) => l.selected);
    shopLines.forEach((l) => (l.selected = next));
  }

  function toggleAll(on?: boolean) {
    const next = on ?? !lines.value.every((l) => l.selected);
    lines.value.forEach((l) => (l.selected = next));
  }

  function remove(id: string) {
    lines.value = lines.value.filter((l) => l.product.id !== id);
  }

  function removeSelected() {
    lines.value = lines.value.filter((l) => !l.selected);
  }

  function selectOnly(ids: string[]) {
    lines.value.forEach((l) => (l.selected = ids.includes(l.product.id)));
  }

  function clear() {
    lines.value = [];
  }

  return {
    lines,
    toast,
    count,
    subtotal,
    freeShippingThreshold,
    freeShipping,
    selectedLines,
    selectedCount,
    goodsTotal,
    freight,
    payTotal,
    groups,
    add,
    setQty,
    toggle,
    toggleShop,
    toggleAll,
    remove,
    removeSelected,
    selectOnly,
    clear,
  };
});
