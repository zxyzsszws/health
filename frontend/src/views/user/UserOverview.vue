<script setup lang="ts">
import { computed, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { orders, coupons, memberStats, favProductIds } from '@/api/user';
import { findListing } from '@/api/shop';
import { latestAnalysis } from '@/api/ai';
import { vitalCards } from '@/api/health';
import { useUserStore } from '@/stores/user';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import type { OrderStatus } from '@/types/user';

useReveal();

const user = useUserStore();
const cart = useCartStore();

const countOf = (s: OrderStatus) => orders.filter((o) => o.status === s).length;

const todos = [
  { label: '待付款', to: '/user/orders?status=pending_pay', count: countOf('pending_pay'), icon: 'coins' },
  { label: '待发货', to: '/user/orders?status=pending_ship', count: countOf('pending_ship'), icon: 'package' },
  { label: '待收货', to: '/user/orders?status=pending_recv', count: countOf('pending_recv'), icon: 'truck' },
  { label: '退款售后', to: '/user/orders', count: 0, icon: 'first-aid' },
];

const nextLevel = memberStats.levels[0];
const gap = computed(() => Math.max(0, nextLevel.need - user.points));
const pct = computed(() => Math.min(100, Math.round((user.points / nextLevel.need) * 100)));

const signed = ref(false);
const weekFilled = memberStats.checkinDays % 7 === 0 ? 7 : memberStats.checkinDays % 7;
const weekDays = ['一', '二', '三', '四', '五', '六', '日'];

function doCheckin() {
  if (signed.value) return;
  signed.value = true;
  user.points += 5;
  cart.toast = '签到成功，积分 +5';
  window.setTimeout(() => (cart.toast = ''), 2200);
}

function trendIcon(t: string) {
  return t === 'up' ? 'trend-up' : t === 'down' ? 'trend-down' : 'caret-down';
}

const shownVitals = vitalCards.slice(0, 3);
const shownCoupons = coupons.filter((c) => c.state === 'unused').slice(0, 2);
const favProducts = computed(() =>
  favProductIds.slice(0, 3).map((id) => findListing(id)).filter((p) => !!p)
);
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
        <RouterLink v-for="t in todos" :key="t.label" :to="t.to" class="todo">
          <Icon class="todo-icon" :name="t.icon" :size="18" />
          <p class="todo-count">
            <span v-if="t.count > 0" class="num">{{ t.count }}</span>
            <span v-else class="none">无</span>
          </p>
          <p class="todo-label">{{ t.label }}</p>
        </RouterLink>
      </div>
    </section>

    <section class="card ov-block reveal" aria-labelledby="lv-h">
      <div class="sec-head">
        <h2 id="lv-h">会员进度</h2>
        <RouterLink class="more" to="/user">积分说明<Icon name="arrow-right" :size="14" /></RouterLink>
      </div>
      <div class="progress">
        <div class="progress-top">
          <span>当前积分 <b class="num">{{ user.points }}</b></span>
          <span class="gap">还差 {{ gap }} 积分升级银卡</span>
        </div>
        <div class="bar" role="progressbar" :aria-valuenow="pct" aria-valuemin="0" aria-valuemax="100">
          <span class="fill" :style="{ width: pct + '%' }"></span>
        </div>
      </div>
      <ul class="levels">
        <li v-for="lv in memberStats.levels" :key="lv.name" class="hairline-top">
          <span class="lv-name">{{ lv.name }}</span>
          <span class="lv-need num">{{ lv.need }} 积分</span>
          <span class="lv-perk">{{ lv.perk }}</span>
        </li>
      </ul>
    </section>

    <section class="card ov-block reveal" aria-labelledby="ck-h">
      <div class="sec-head">
        <div>
          <h2 id="ck-h">每日签到</h2>
          <p>已连续签到 {{ memberStats.checkinDays }} 天。</p>
        </div>
        <button class="btn primary sm" type="button" :disabled="signed" @click="doCheckin">
          <Icon name="calendar-check" :size="14" />{{ signed ? '今日已签到' : '签到' }}
        </button>
      </div>
      <div class="week">
        <div v-for="(d, i) in weekDays" :key="d" class="cell" :class="{ on: i < weekFilled }">
          <span class="dot"></span>
          <em>周{{ d }}</em>
        </div>
      </div>
    </section>

    <section class="card ov-block reveal" aria-labelledby="tg-h">
      <div class="sec-head">
        <h2 id="tg-h">最新舌象</h2>
        <span class="chip">{{ latestAnalysis.capturedAt }}</span>
      </div>
      <div class="tongue">
        <div class="tg-main">
          <p class="tg-syn">{{ latestAnalysis.syndrome }}</p>
          <p class="tg-conf">体质倾向判定置信度 <b class="num">{{ latestAnalysis.confidence }}%</b></p>
          <p class="tg-line">{{ latestAnalysis.summary }}</p>
        </div>
        <div class="tg-act">
          <RouterLink class="btn primary sm" to="/ai/report/t-1">看报告</RouterLink>
          <RouterLink class="btn ghost sm" to="/ai/tongue">复测</RouterLink>
        </div>
      </div>
    </section>

    <section class="card ov-block reveal" aria-labelledby="vt-h">
      <div class="sec-head">
        <h2 id="vt-h">体征摘要</h2>
        <RouterLink class="more" to="/health">全部指标<Icon name="arrow-right" :size="14" /></RouterLink>
      </div>
      <div class="vitals">
        <div v-for="v in shownVitals" :key="v.type" class="vital hairline-top">
          <div class="v-l">
            <p class="v-label">{{ v.label }}</p>
            <p class="v-val"><span class="num">{{ v.value }}</span> <em>{{ v.unit }}</em></p>
          </div>
          <div class="v-r">
            <span class="v-trend" :class="v.state">
              <Icon :name="trendIcon(v.trend)" :size="14" />
              <span class="num">{{ v.delta }}</span>
            </span>
            <span class="v-state" :class="v.state">{{ v.state === 'normal' ? '正常' : '需关注' }}</span>
          </div>
        </div>
      </div>
    </section>

    <section class="card ov-block reveal" aria-labelledby="cp-h">
      <div class="sec-head">
        <h2 id="cp-h">优惠券</h2>
        <span class="chip num">{{ coupons.filter((c) => c.state === 'unused').length }} 张可用</span>
      </div>
      <div class="coupons">
        <div v-for="c in shownCoupons" :key="c.id" class="coupon">
          <div class="cp-val"><span class="sym">¥</span><span class="num">{{ c.value }}</span></div>
          <div class="cp-body">
            <p class="cp-title">{{ c.title }}</p>
            <p class="cp-line">满 {{ c.threshold }} 可用，{{ c.scope }}</p>
            <p class="cp-exp">有效期至 {{ c.expires }}</p>
          </div>
        </div>
      </div>
    </section>

    <section class="ov-block reveal" aria-labelledby="fav-h">
      <div class="sec-head">
        <h2 id="fav-h">最近常看</h2>
        <RouterLink class="more" to="/user/favorites">我的收藏<Icon name="arrow-right" :size="14" /></RouterLink>
      </div>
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

  &:hover {
    border-color: var(--brand-line);
    background: var(--brand-tint);
  }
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

.week {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 8px;

  .cell {
    display: grid;
    justify-items: center;
    gap: 6px;
    padding: 12px 0;
    border: 1px solid var(--line);
    border-radius: var(--radius-md);
    background: var(--surface-2);

    .dot {
      width: 14px;
      height: 14px;
      border-radius: 50%;
      background: var(--surface-3);
    }

    em {
      font-style: normal;
      font-size: 11.5px;
      color: var(--ink-3);
    }

    &.on {
      border-color: var(--brand-line);
      background: var(--brand-tint);

      .dot {
        background: var(--brand);
      }

      em {
        color: var(--brand);
      }
    }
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

.coupons {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 12px;
}

.coupon {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px;
  border: 1px solid var(--brand-line);
  border-radius: var(--radius-md);
  background: var(--brand-tint);

  .cp-val {
    display: flex;
    align-items: baseline;
    color: var(--brand);
    font-weight: 700;

    .sym {
      font-size: 15px;
    }

    .num {
      font-size: 30px;
      letter-spacing: -0.02em;
    }
  }

  .cp-title {
    font-size: 14px;
    font-weight: 600;
  }

  .cp-line {
    margin-top: 2px;
    color: var(--ink-2);
    font-size: 12.5px;
  }

  .cp-exp {
    margin-top: 2px;
    color: var(--ink-3);
    font-size: 11.5px;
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

  .coupons,
  .fav-grid {
    grid-template-columns: 1fr;
  }
}
</style>
