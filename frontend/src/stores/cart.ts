import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import type { CartLine, Product } from '@/types/shop';

export const useCartStore = defineStore('cart', () => {
  const lines = ref<CartLine[]>([]);
  const drawerOpen = ref(false);
  const toast = ref('');

  const count = computed(() => lines.value.reduce((sum, l) => sum + l.qty, 0));
  const subtotal = computed(() => lines.value.reduce((sum, l) => sum + l.qty * l.product.price, 0));
  const freeShipping = computed(() => subtotal.value >= 199);

  function add(product: Product, qty = 1) {
    const hit = lines.value.find((l) => l.product.id === product.id);
    if (hit) hit.qty = Math.min(hit.qty + qty, product.stock);
    else lines.value.push({ product, qty });
    toast.value = `${product.name} 已加入购物车`;
    window.setTimeout(() => (toast.value = ''), 2200);
  }

  function setQty(id: string, qty: number) {
    const hit = lines.value.find((l) => l.product.id === id);
    if (!hit) return;
    hit.qty = Math.max(1, Math.min(qty, hit.product.stock));
  }

  function remove(id: string) {
    lines.value = lines.value.filter((l) => l.product.id !== id);
  }

  function clear() {
    lines.value = [];
  }

  return { lines, drawerOpen, toast, count, subtotal, freeShipping, add, setQty, remove, clear };
});
