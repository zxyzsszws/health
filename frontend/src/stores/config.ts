import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { publicConfig } from '@/api/user-api';
import type { SysConfigPublic } from '@/types/api';

/**
 * `GET /user/sys-config/public`（API接口文档.md §3.3）的进程内缓存。
 *
 * §8.2 要求前端不再硬编码包邮门槛 199 / 基础运费 8 —— 这两个数字的唯一来源是
 * SYS_CONFIG。配置改动不频繁，一次会话只拉一次；失败时退回文档 §3.3 的默认值，
 * 保证购物车不至于整页报错。
 */
const FALLBACK: SysConfigPublic = {
  freeShippingThreshold: '199.00',
  baseFreightAmount: '8.00',
  deliveryMorningExtraFee: '12.00',
  lowStockThreshold: 50,
  cartMaxLines: 50,
  orderHoldMinutes: 30,
  pointsDeductMinPoints: 200,
  pointsDeductMaxAmount: '2.00',
  pointsPerYuan: 100,
  levelSilverGrowth: 3000,
  levelGoldGrowth: 6000,
  communityBannedClaimsEnabled: true,
  communityMediaMax: 3,
  communityTagMax: 5,
  addressMaxCount: 20,
  homeConfig: null,
  constitutionQuestionnaire: null,
};

export const useConfigStore = defineStore('config', () => {
  const config = ref<SysConfigPublic>({ ...FALLBACK });
  const loaded = ref(false);
  const loading = ref(false);

  let pending: Promise<void> | null = null;

  async function ensureLoaded(): Promise<void> {
    if (loaded.value) return;
    if (pending) return pending;
    loading.value = true;
    pending = publicConfig()
      .then((value) => {
        config.value = { ...FALLBACK, ...value };
        loaded.value = true;
      })
      .catch(() => {
        // 配置拉取失败不阻塞购物车：继续用默认值，下次进页面再试
        loaded.value = false;
      })
      .finally(() => {
        loading.value = false;
        pending = null;
      });
    return pending;
  }

  const freeShippingThreshold = computed(() => Number(config.value.freeShippingThreshold));
  const baseFreightAmount = computed(() => Number(config.value.baseFreightAmount));
  const pointsDeductMinPoints = computed(() => config.value.pointsDeductMinPoints);
  const pointsDeductMaxAmount = computed(() => Number(config.value.pointsDeductMaxAmount));
  const lowStockThreshold = computed(() => config.value.lowStockThreshold);
  const addressMaxCount = computed(() => config.value.addressMaxCount);

  return {
    config,
    loaded,
    loading,
    ensureLoaded,
    freeShippingThreshold,
    baseFreightAmount,
    pointsDeductMinPoints,
    pointsDeductMaxAmount,
    lowStockThreshold,
    addressMaxCount,
  };
});
