import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { ApiError, errorMessage } from '@/api/http';
import {
  cartAdd,
  cartBatchRemove,
  cartCheckAll,
  cartRemove,
  cartSetChecked,
  cartSetQuantity,
  cartView,
} from '@/api/shop-api';
import { useConfigStore } from '@/stores/config';
import { useUserStore } from '@/stores/user';
import type { CartGroupVO, CartLineVO, CartVO } from '@/types/shop-api';
import { num } from '@/utils/format';

/**
 * 购物车 —— 全部走服务端（API接口文档.md §4.2.5）。
 *
 * 三条与 mock 时代的根本差异：
 * - **金额只有一个来源**：`summary` 里的 `goodsAmount/freightAmount/payAmount`（§8.2 删除前端
 *   本地运费与应付估算）。前端不再自己乘加，也不再有 199/8 的硬编码。
 * - **写接口全部返回 `data: null`**，所以每个动作之后都要重新 `GET /shop/cart-item`。
 *   为了让连点 +1 不产生竞态，写请求串行排队（`queue`），读请求只在队尾刷新一次。
 * - **加购的入参是 `skuId`**，不是商品对象；`skuId` 由商品卡片的 `ProductCardVO.skuId` 下发。
 */
export const useCartStore = defineStore('cart', () => {
  const config = useConfigStore();
  const user = useUserStore();

  const data = ref<CartVO | null>(null);
  const loading = ref(false);
  const loaded = ref(false);
  /** 最近一次写操作/读取的错误文案，视图按需展示 */
  const error = ref('');
  /** 全局 toast 通道（布局层渲染），加购、收藏、复制等提示共用 */
  const toast = ref('');

  /** 写请求串行队列：连点数量增减时保证最终数量与服务端一致。 */
  let queue: Promise<unknown> = Promise.resolve();

  function enqueue<T>(task: () => Promise<T>): Promise<T> {
    const next = queue.then(task, task);
    queue = next.catch(() => undefined);
    return next;
  }

  const groups = computed<CartGroupVO[]>(() => data.value?.groups ?? []);
  /** 扁平行列表，按服务端分组顺序展开。 */
  const lines = computed<CartLineVO[]>(() => groups.value.flatMap((g) => g.lines));
  const selectedLines = computed(() => lines.value.filter((l) => l.checked));

  const count = computed(() => data.value?.summary.count ?? 0);
  const selectedCount = computed(() => data.value?.summary.selectedCount ?? 0);
  const goodsTotal = computed(() => num(data.value?.summary.goodsAmount));
  const freight = computed(() => num(data.value?.summary.freightAmount));
  const payTotal = computed(() => num(data.value?.summary.payAmount));
  const freeShipping = computed(() => data.value?.summary.freeShipping ?? false);
  const thresholdGap = computed(() => num(data.value?.summary.thresholdGap));
  const lowStockThreshold = computed(
    () => data.value?.summary.lowStockThreshold ?? config.lowStockThreshold
  );
  /** 包邮门槛只用于「再买 ¥N 包邮」文案，来自 SYS_CONFIG。 */
  const freeShippingThreshold = computed(() => config.freeShippingThreshold);
  const allSelected = computed(
    () => lines.value.length > 0 && lines.value.every((l) => l.checked)
  );

  function notify(message: string) {
    toast.value = message;
    window.setTimeout(() => {
      if (toast.value === message) toast.value = '';
    }, 2200);
  }

  /** 拉取整车。未登录直接清空，不发请求（购物车接口全部需要登录态）。 */
  async function refresh(): Promise<void> {
    if (!user.loggedIn) {
      data.value = null;
      loaded.value = true;
      return;
    }
    loading.value = true;
    error.value = '';
    try {
      data.value = await cartView();
      loaded.value = true;
    } catch (e) {
      if (e instanceof ApiError && e.sessionInvalid) {
        data.value = null;
      } else {
        error.value = errorMessage(e);
      }
    } finally {
      loading.value = false;
    }
  }

  /** 路由守卫/布局挂载时调用，一次会话只拉一次；登录状态变化后需要手动 `refresh`。 */
  async function ensureLoaded(): Promise<void> {
    // SYS_CONFIG 与购物车一起拉：包邮门槛/运费/低库存阈值都来自它，没加载过就会一直用
    // stores/config.ts 的 FALLBACK（199/8），等于硬编码换个地方待着（§8.2）。
    // 两者互不阻塞——配置失败不应把购物车也拖成空。
    await Promise.all([config.ensureLoaded(), loaded.value ? Promise.resolve() : refresh()]);
  }

  /** 写操作统一出口：串行执行 → 重新拉取整车。失败时抛出，由调用方决定是否提示。 */
  function mutate(task: () => Promise<void>): Promise<void> {
    return enqueue(async () => {
      await task();
      await refresh();
    });
  }

  /**
   * 加购。返回是否成功——调用方据此决定是否提示「已加入购物车」。
   *
   * 未登录时后端返回 401，拦截器会清令牌并跳登录页；这里只负责给出提示。
   */
  async function add(skuId: string | null | undefined, quantity = 1): Promise<boolean> {
    if (!skuId) {
      notify('该商品暂无在售规格');
      return false;
    }
    if (!user.loggedIn) {
      notify('请先登录后再加入购物车');
      return false;
    }
    try {
      await mutate(() => cartAdd(skuId, quantity));
      return true;
    } catch (e) {
      notify(errorMessage(e));
      return false;
    }
  }

  async function setQty(skuId: string, quantity: number) {
    if (quantity < 1) return;
    try {
      await mutate(() => cartSetQuantity(skuId, quantity));
    } catch (e) {
      notify(errorMessage(e));
    }
  }

  async function toggle(skuId: string, on?: boolean) {
    const line = lines.value.find((l) => l.skuId === skuId);
    if (!line) return;
    try {
      await mutate(() => cartSetChecked(skuId, on ?? !line.checked));
    } catch (e) {
      notify(errorMessage(e));
    }
  }

  /** 整店勾选：服务端没有「按店铺勾选」接口，逐行下发（行数上限 50，可接受）。 */
  async function toggleShop(shopId: string, on?: boolean) {
    const group = groups.value.find((g) => g.shopId === shopId);
    if (!group?.lines.length) return;
    const next = on ?? !group.lines.every((l) => l.checked);
    const targets = group.lines.filter((l) => l.checked !== next);
    try {
      await enqueue(async () => {
        for (const line of targets) {
          await cartSetChecked(line.skuId, next);
        }
        await refresh();
      });
    } catch (e) {
      notify(errorMessage(e));
    }
  }

  async function toggleAll(on?: boolean) {
    if (!lines.value.length) return;
    const next = on ?? !allSelected.value;
    try {
      await mutate(() => cartCheckAll(next));
    } catch (e) {
      notify(errorMessage(e));
    }
  }

  async function remove(skuId: string) {
    try {
      await mutate(() => cartRemove(skuId));
    } catch (e) {
      notify(errorMessage(e));
    }
  }

  /** 批量删除已勾选行（下单成功后服务端也会清，这里只用于「批量删除」按钮）。 */
  async function removeSelected() {
    const ids = selectedLines.value.map((l) => l.skuId);
    if (!ids.length) return;
    try {
      await mutate(() => cartBatchRemove(ids));
    } catch (e) {
      notify(errorMessage(e));
    }
  }

  async function clear() {
    const ids = lines.value.map((l) => l.skuId);
    if (!ids.length) return;
    try {
      await mutate(() => cartBatchRemove(ids));
    } catch (e) {
      notify(errorMessage(e));
    }
  }

  /** 退出登录时清空本地视图，避免下一位登录者看到上一位的购物车。 */
  function reset() {
    data.value = null;
    loaded.value = false;
    error.value = '';
  }

  return {
    data,
    groups,
    lines,
    selectedLines,
    loading,
    loaded,
    error,
    toast,
    count,
    selectedCount,
    goodsTotal,
    freight,
    payTotal,
    freeShipping,
    thresholdGap,
    lowStockThreshold,
    freeShippingThreshold,
    allSelected,
    refresh,
    ensureLoaded,
    add,
    setQty,
    toggle,
    toggleShop,
    toggleAll,
    remove,
    removeSelected,
    clear,
    reset,
    notify,
  };
});
