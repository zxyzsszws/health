<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { listFavorites } from '@/api/community';
import { memberStats as fetchMemberStats } from '@/api/user-api';
import { useCards } from '@/composables/useCards';
import { getLatestAnalysis } from '@/api/ai';
import { getVitalCards } from '@/api/health';
import type { TongueAnalysis } from '@/types/ai';
import type { VitalCard } from '@/types/health';
import { useUserStore } from '@/stores/user';
import { useReveal } from '@/composables/useReveal';
import { errorMessage } from '@/api/http';
import type { MemberStats } from '@/types/api';

useReveal();

const user = useUserStore();

/* ---------- 会员等级 + 订单待办（GET /user/user/member-stats，§4.1.3） ----------
 * 待办角标随会员卡片一次返回（服务端经 §5.4 #6 从 shop 取回后并入），不再单独调
 * /shop/order-main/status-count：个人中心首屏只要「有几单待办」，多打一个接口只会多
 * 一条可能失败的链路。shop 不可用时 orderCount 为 null（§7 降级），这里按 0 显示。 */
const stats = ref<MemberStats | null>(null);
const statsLoading = ref(false);
const statsError = ref('');

async function loadStats() {
  statsLoading.value = true;
  statsError.value = '';
  try {
    stats.value = await fetchMemberStats();
  } catch (error) {
    statsError.value = errorMessage(error);
  } finally {
    statsLoading.value = false;
  }
}

const latestAnalysis = ref<TongueAnalysis | null>(null);
const healthError = ref('');
const shownVitals = ref<VitalCard[]>([]);
async function loadHealthSummary() {
  const results = await Promise.allSettled([getLatestAnalysis(), getVitalCards()]);
  if (results[0].status === 'fulfilled') latestAnalysis.value = results[0].value;
  if (results[1].status === 'fulfilled') shownVitals.value = results[1].value.records.slice(0, 3);
  const failure = results.find((result) => result.status === 'rejected');
  healthError.value = failure?.status === 'rejected' ? errorMessage(failure.reason) : '';
}
onMounted(() => {
  void loadStats();
  void loadHealthSummary();
  void listFavorites('product').then(result => {
    favIds.value = result.records.filter(row => !row.offShelf).slice(0, 3).map(row => row.targetId);
  }).catch(error => { favoritesError.value = errorMessage(error); });
});

const todos = computed<{ label: string; to: string; count: number; icon: string; disabled?: boolean }[]>(() => [
  {
    label: '待付款',
    to: '/user/orders?status=pending_pay',
    count: stats.value?.orderCount?.pendingPay ?? 0,
    icon: 'coins',
  },
  {
    label: '待发货',
    to: '/user/orders?status=pending_ship',
    count: stats.value?.orderCount?.pendingShip ?? 0,
    icon: 'package',
  },
  {
    label: '待收货',
    to: '/user/orders?status=pending_recv',
    count: stats.value?.orderCount?.pendingRecv ?? 0,
    icon: 'truck',
  },
  // 售后未开通（8201），固定 0；入口保留但明确标注，不把跳转订单页当作售后
  { label: '退款售后', to: '/user/orders', count: 0, icon: 'first-aid', disabled: true },
]);

const currentLevelName = computed(() => stats.value?.currentLevel.name ?? user.level ?? '普通卡');
const growth = computed(() => stats.value?.growthValue ?? user.growthValue);
const nextLevel = computed(() => stats.value?.nextLevel ?? null);
/** gap 由服务端算（nextLevel.gap）；GOLD 时 nextLevel 为 null，不画进度条 */
const gap = computed(() => nextLevel.value?.gap ?? 0);
const pct = computed(() => {
  const target = nextLevel.value?.need ?? 0;
  if (!target) return 100;
  return Math.min(100, Math.max(0, Math.round((growth.value / target) * 100)));
});

function trendIcon(t: string) {
  return t === 'up' ? 'trend-up' : t === 'down' ? 'trend-down' : 'caret-down';
}

const favoritesError = ref('');
const favIds = ref<string[]>([]);
const { cards: favProducts } = useCards(favIds);
</script>

<template>
  <div class="ov">
    <section class="card ov-block reveal" aria-labelledby="todo-h">
      <div class="sec-head">
        <div>
          <h2 id="todo-h">待办事项</h2>
          <p>点击任一状态可查看对应订单。</p>
        </div>
        <RouterLink class="more" to="/user/orders">全部订单<Icon name="arrow-right" :size="14" /></RouterLink>
      </div>
      <div class="todo-row">
        <RouterLink v-for="t in todos" :key="t.label" :to="t.to" class="todo" :class="{ off: t.disabled }">
          <Icon class="todo-icon" :name="t.icon" :size="18" />
          <p class="todo-count">
            <span v-if="t.count > 0" class="num">{{ t.count }}</span>
            <span v-else class="none">无</span>
          </p>
          <p class="todo-label">{{ t.label }}</p>
          <em v-if="t.disabled" class="todo-note">未开通</em>
        </RouterLink>
      </div>
    </section>

    <section class="card ov-block reveal" aria-labelledby="lv-h">
      <div class="sec-head">
        <h2 id="lv-h">会员进度</h2>
        <span class="more-note">成长值由服务端管理</span>
      </div>

      <p v-if="statsError" class="stats-error" role="alert">
        <Icon name="warning-circle" :size="13" />{{ statsError }}
        <button class="lnk" type="button" @click="loadStats">重试</button>
      </p>

      <div class="progress">
        <div class="progress-top">
          <span>
            当前等级 <b>{{ currentLevelName }}</b> · 成长值 <b class="num">{{ growth }}</b>
          </span>
          <span v-if="nextLevel" class="gap">
            还差 {{ gap }} 成长值升级{{ nextLevel.name }}
          </span>
          <span v-else-if="stats" class="gap">已是最高等级</span>
          <span v-else class="gap">会员信息加载中…</span>
        </div>
        <div
          v-if="nextLevel"
          class="bar"
          role="progressbar"
          :aria-valuenow="pct"
          aria-valuemin="0"
          aria-valuemax="100"
        >
          <span class="fill" :style="{ width: pct + '%' }"></span>
        </div>
      </div>

      <ul v-if="stats" class="levels">
        <li v-for="lv in stats.levels" :key="lv.code" class="hairline-top">
          <span class="lv-name" :class="{ on: lv.code === stats.currentLevel.code }">{{ lv.name }}</span>
          <span class="lv-need num">成长值 {{ lv.need }}</span>
          <span class="lv-perk">{{ lv.code === stats.currentLevel.code ? '当前等级' : '' }}</span>
        </li>
      </ul>
      <p v-else-if="statsLoading" class="stats-loading">会员信息加载中…</p>
    </section>

    <!-- 签到卡片已隐藏：v1.5 无签到表，8205（API接口文档.md §7） -->

    <section class="card ov-block reveal" aria-labelledby="tg-h">
      <div class="sec-head">
        <h2 id="tg-h">最新体质自评</h2>
        <span v-if="latestAnalysis" class="chip">{{ latestAnalysis.analyzedAt }}</span>
      </div>
      <p v-if="healthError" class="stats-error" role="alert">{{ healthError }}</p>
      <p v-if="!latestAnalysis" class="stats-loading">暂无报告，<RouterLink to="/health/assessment">前往体质自评</RouterLink></p>
      <div v-else class="tongue">
        <div class="tg-main">
          <p class="tg-syn">{{ latestAnalysis.syndrome }}</p>
          <p class="tg-line">{{ latestAnalysis.summary }}</p>
        </div>
        <div class="tg-act">
          <RouterLink class="btn primary sm" :to="`/health/assessment/${latestAnalysis.id}`">看报告</RouterLink>
          <RouterLink class="btn ghost sm" to="/health/assessment">复测</RouterLink>
        </div>
      </div>
    </section>

    <section class="card ov-block reveal" aria-labelledby="vt-h">
      <div class="sec-head">
        <h2 id="vt-h">体征摘要</h2>
        <RouterLink class="more" to="/health/vitals">全部指标<Icon name="arrow-right" :size="14" /></RouterLink>
      </div>
      <div class="vitals">
        <div v-for="v in shownVitals" :key="v.type" class="vital hairline-top">
          <div class="v-l">
            <p class="v-label">{{ v.label }}</p>
            <p class="v-val"><span class="num">{{ v.displayValue ?? '—' }}</span> <em>{{ v.unit }}</em></p>
          </div>
          <div class="v-r">
            <span class="v-trend" :class="v.abnormalState">
              <Icon :name="trendIcon(v.trend ?? '')" :size="14" />
              <span class="num">{{ v.delta1 ?? '—' }}</span>
            </span>
            <span class="v-state" :class="v.abnormalState">{{ !v.abnormalState ? '暂无记录' : v.abnormalState === 'normal' ? '正常' : '需关注' }}</span>
          </div>
        </div>
      </div>
    </section>

    <!-- 优惠券整块移除：v1.5 无券能力，8203（API接口文档.md §8.2） -->

    <section class="ov-block reveal" aria-labelledby="fav-h">
      <div class="sec-head">
        <h2 id="fav-h">最近收藏</h2>
        <RouterLink class="more" to="/user/favorites">我的收藏<Icon name="arrow-right" :size="14" /></RouterLink>
      </div>
      <p v-if="favoritesError" role="alert">{{ favoritesError }}</p>
      <p v-else-if="!favProducts.length" class="stats-loading">暂无商品收藏，可在商品详情页点击星标收藏。</p>
      <div class="fav-grid">
        <ProductCard v-for="p in favProducts" :key="p.id" :product="p" compact />
      </div>
    </section>
  </div>
</template>

<style scoped lang="scss">
.ov {
  display: grid;
  gap: 14px;
}

.ov-block {
  padding: 18px 20px;
}

.sec-head {
  margin-bottom: 14px;

  h2 {
    font-size: 16px;
    font-weight: 700;
  }

  p {
    margin-top: 2px;
    color: var(--ink-3);
    font-size: 12.5px;
  }
}

.more {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--brand);
  font-size: 13px;

  &:hover {
    color: var(--brand-600);
  }
}

.more-note {
  color: var(--ink-3);
  font-size: 12.5px;
}

.todo-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}

.todo {
  display: grid;
  justify-items: start;
  gap: 4px;
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: var(--surface-2);

  .todo-icon {
    color: var(--brand);
  }

  .todo-count {
    font-size: 26px;
    font-weight: 700;
    line-height: 1;

    .none {
      font-size: 16px;
      color: var(--ink-3);
      font-weight: 500;
    }
  }

  .todo-label {
    color: var(--ink-2);
    font-size: 13px;
  }

  .todo-note {
    color: var(--ink-3);
    font-size: 11px;
    font-style: normal;
  }

  &.off {
    .todo-icon {
      color: var(--ink-3);
    }

    &:hover {
      border-color: var(--line);
      background: var(--surface-2);
    }
  }

  &:hover {
    border-color: var(--brand-line);
    background: var(--brand-tint);
  }
}

.stats-error {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 10px;
  color: var(--trade);
  font-size: 12px;

  .lnk {
    border: 0;
    background: none;
    color: var(--brand);
    font-size: 12px;
    text-decoration: underline;
    cursor: pointer;
  }
}

.stats-loading {
  margin-top: 12px;
  color: var(--ink-3);
  font-size: 12px;
}

.progress-top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
  font-size: 13px;

  b {
    color: var(--brand);
    font-size: 16px;
    font-weight: 700;
  }

  .gap {
    color: var(--ink-3);
    font-size: 12.5px;
  }
}

.bar {
  height: 8px;
  border-radius: var(--radius-pill);
  background: var(--surface-3);
  overflow: hidden;

  .fill {
    display: block;
    height: 100%;
    border-radius: var(--radius-pill);
    background: var(--brand);
    transition: width 0.5s var(--ease);
  }
}

.levels {
  margin-top: 14px;
  display: grid;

  li {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 10px 0;
    font-size: 13px;
  }

  .lv-name {
    font-weight: 600;

    &.on {
      color: var(--brand);
    }
  }

  .lv-need {
    color: var(--ink-3);
    font-size: 12px;
  }

  .lv-perk {
    margin-left: auto;
    color: var(--ink-2);
    text-align: right;
    font-size: 12.5px;
  }
}

.tongue {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;

  .tg-syn {
    font-size: 16px;
    font-weight: 700;
  }

  .tg-conf {
    margin-top: 2px;
    color: var(--ink-2);
    font-size: 13px;

    b {
      color: var(--brand);
    }
  }

  .tg-line {
    margin-top: 8px;
    max-width: 60ch;
    color: var(--ink-3);
    font-size: 12.5px;
    line-height: 1.7;
  }

  .tg-act {
    display: flex;
    gap: 8px;
  }
}

.vitals {
  display: grid;
  gap: 2px;

  .vital {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 14px;
    padding: 12px 0;
  }

  .v-label {
    color: var(--ink-2);
    font-size: 13px;
  }

  .v-val {
    margin-top: 2px;
    font-size: 20px;
    font-weight: 700;

    em {
      font-style: normal;
      font-size: 12px;
      color: var(--ink-3);
      font-weight: 400;
      margin-left: 3px;
    }
  }

  .v-r {
    display: grid;
    justify-items: end;
    gap: 4px;
  }

  .v-trend {
    display: inline-flex;
    align-items: center;
    gap: 3px;
    font-size: 12.5px;

    &.watch,
    &.high {
      color: var(--trade);
    }

    &.normal {
      color: var(--brand);
    }
  }

  .v-state {
    padding: 1px 8px;
    border-radius: var(--radius-chip);
    font-size: 11.5px;
    font-weight: 600;

    &.watch,
    &.high {
      background: var(--trade-tint);
      color: var(--trade);
    }

    &.normal {
      background: var(--brand-tint);
      color: var(--brand);
    }
  }
}

.fav-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  align-items: start;
}

@media (max-width: 640px) {
  .todo-row {
    grid-template-columns: repeat(2, 1fr);
  }

  .fav-grid {
    grid-template-columns: 1fr;
  }
}
</style>
