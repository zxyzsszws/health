import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import type { CartLine, Product } from '@/types/shop';
import { coupons } from '@/api/user';
import { findListing, shopForProduct } from '@/api/shop';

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

export const useCartStore = defineStore('cart', () => {
  const lines = ref<CartLine[]>(seedLines());
  const toast = ref('');
  const couponId = ref<string | null>(null);

  const count = computed(() => lines.value.reduce((sum, l) => sum + l.qty, 0));
  const subtotal = computed(() => lines.value.reduce((sum, l) => sum + l.qty * l.product.price, 0));
  const freeShipping = computed(() => subtotal.value >= 199);

  const selectedLines = computed(() => lines.value.filter((l) => l.selected));
  const selectedCount = computed(() => selectedLines.value.reduce((sum, l) => sum + l.qty, 0));
  const goodsTotal = computed(
    () => Math.round(selectedLines.value.reduce((sum, l) => sum + l.qty * l.product.price, 0) * 100) / 100
  );

  const applicableCoupons = computed(() =>
    coupons.filter((c) => c.state === 'unused' && goodsTotal.value >= c.threshold)
  );

  const activeCoupon = computed(() => {
    if (couponId.value) {
      const hit = applicableCoupons.value.find((c) => c.id === couponId.value);
      if (hit) return hit;
    }
    return applicableCoupons.value.reduce<(typeof coupons)[number] | null>(
      (best, c) => (!best || c.value > best.value ? c : best),
      null
    );
  });

  const discount = computed(() => activeCoupon.value?.value ?? 0);
  const freight = computed(() => {
    if (!selectedLines.value.length) return 0;
    return goodsTotal.value - discount.value >= 199 ? 0 : 8;
  });
  const payTotal = computed(() => Math.max(0, Math.round((goodsTotal.value - discount.value + freight.value) * 100) / 100));

  const groups = computed(() => {
    const map = new Map<string, { shopId: string; shopName: string; tag: string; lines: CartLine[] }>();
    lines.value.forEach((l) => {
      const shop = shopForProduct(l.product);
      if (!map.has(shop.id)) {
        map.set(shop.id, { shopId: shop.id, shopName: shop.display, tag: shop.tag, lines: [] });
      }
      map.get(shop.id)!.lines.push(l);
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
    const shopLines = lines.value.filter((l) => shopForProduct(l.product).id === shopId);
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
    couponId.value = null;
  }

  return {
    lines,
    toast,
    couponId,
    count,
    subtotal,
    freeShipping,
    selectedLines,
    selectedCount,
    goodsTotal,
    applicableCoupons,
    activeCoupon,
    discount,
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
