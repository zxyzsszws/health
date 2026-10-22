<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { orders, statusTabs, statusLabel, orderItemsTotal } from '@/api/mock-user';
import { findListing, findShop } from '@/api/shop';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import { yuan } from '@/utils/format';
import type { Order, OrderStatus } from '@/types/user';

useReveal();

const route = useRoute();
const router = useRouter();
const cart = useCartStore();

const overrides = ref<Record<string, OrderStatus>>({});
const reminded = ref<Record<string, boolean>>({});
const notes = ref<Record<string, string>>({});

const active = computed(() => (route.query.status as string) || 'all');

function eff(o: Order): OrderStatus {
  return overrides.value[o.id] ?? o.status;
}

const list = computed(() =>
  orders.filter((o) => (active.value === 'all' ? true : eff(o) === active.value))
);

const spend = computed(() =>
  orders
    .filter((o) => ['pending_pay', 'pending_ship', 'pending_recv', 'completed'].includes(o.status))
    .reduce((s, o) => s + orderItemsTotal(o.items), 0)
);

function shopTag(shopId: string) {
  return findShop(shopId)?.tag ?? '商家';
}

function badgeClass(s: OrderStatus) {
  if (s === 'pending_pay') return 'trade';
  if (s === 'pending_ship' || s === 'pending_recv') return 'brand';
  return 'muted';
}

function goTab(key: string) {
  router.push(key === 'all' ? '/user/orders' : { path: '/user/orders', query: { status: key } });
}

function mark(id: string, to: OrderStatus, note: string) {
  overrides.value = { ...overrides.value, [id]: to };
  notes.value = { ...notes.value, [id]: note };
}

function pay(o: Order) {
  mark(o.id, 'pending_ship', '演示环境已记为付款成功，等待商家备货');
}

function cancel(o: Order) {
  mark(o.id, 'closed', '该订单已在演示中取消，数据仍保留在本机');
}

function remind(o: Order) {
  reminded.value = { ...reminded.value, [o.id]: true };
}

function confirmRecv(o: Order) {
  mark(o.id, 'completed', '已确认收货，演示交易标记为完成');
}

function reBuy(o: Order) {
  o.items.forEach((it) => {
    const p = findListing(it.id);
    if (p) cart.add(p, it.qty, it.specs);
  });
}

function review(o: Order) {
  cart.toast = `${o.id} 的评价入口为演示占位`;
  window.setTimeout(() => (cart.toast = ''), 2200);
}
</script>

<template>
  <div class="ord">
    <div class="sec-head">
      <div>
        <h1>我的订单</h1>
        <p>共 <b class="num">{{ list.length }}</b> 笔订单，累计消费 ¥{{ yuan(spend) }}。</p>
      </div>
    </div>

    <div class="tabs" role="tablist" aria-label="订单状态">
      <button
        v-for="t in statusTabs"
        :key="t.key"
        type="button"
        role="tab"
        :aria-selected="active === t.key"
        :class="{ on: active === t.key }"
        @click="goTab(t.key)"
      >
        {{ t.label }}
      </button>
    </div>

    <div v-if="list.length" class="ord-list">
      <article v-for="o in list" :key="o.id" class="card ocard reveal">
        <header class="oh">
          <RouterLink class="shop" :to="`/shop/brand/${o.shopId}`">
            <Icon name="storefront" :size="15" />
            <span>{{ o.shopName }}</span>
          </RouterLink>
          <span class="chip">{{ shopTag(o.shopId) }}</span>
          <span class="ono">订单号 <b class="num">{{ o.id }}</b></span>
          <span class="otime">{{ o.createdAt }}</span>
        </header>

        <ul class="oitems">
          <li v-for="it in o.items" :key="it.id + it.specs" class="oitem">
            <RouterLink class="thumb" :to="`/shop/product/${it.id}`" :aria-label="`查看 ${it.name}`">
              <img :src="it.image" :alt="it.imageAlt" loading="lazy" />
            </RouterLink>
            <div class="oinfo">
              <RouterLink class="oname" :to="`/shop/product/${it.id}`">{{ it.name }}</RouterLink>
              <p class="ospec">{{ it.specs }}</p>
            </div>
            <p class="oqty num">×{{ it.qty }}</p>
            <p class="oprice price num"><i class="sym">¥</i>{{ yuan(it.price) }}</p>
          </li>
        </ul>

        <footer class="of">
          <span class="badge" :class="badgeClass(eff(o))">{{ statusLabel[eff(o)] }}</span>
          <p class="ototal">实付 <span class="price num"><i class="sym">¥</i>{{ yuan(o.payTotal) }}</span></p>
          <div class="oacts">
            <RouterLink class="btn ghost sm" :to="`/user/orders/${o.id}`">订单详情</RouterLink>
            <template v-if="eff(o) === 'pending_pay'">
              <button class="btn ghost sm" type="button" @click="cancel(o)">取消订单</button>
              <button class="btn primary sm" type="button" @click="pay(o)">立即付款</button>
            </template>
            <template v-else-if="eff(o) === 'pending_ship'">
              <button class="btn ghost sm" type="button" :disabled="reminded[o.id]" @click="remind(o)">
                {{ reminded[o.id] ? '已提醒' : '提醒发货' }}
              </button>
            </template>
            <template v-else-if="eff(o) === 'pending_recv'">
              <RouterLink class="btn ghost sm" :to="`/user/orders/${o.id}`">查看物流</RouterLink>
              <button class="btn primary sm" type="button" @click="confirmRecv(o)">确认收货</button>
            </template>
            <template v-else-if="eff(o) === 'completed'">
              <button class="btn ghost sm" type="button" @click="review(o)">写评价</button>
              <button class="btn primary sm" type="button" @click="reBuy(o)">再次购买</button>
            </template>
          </div>
        </footer>

        <p v-if="notes[o.id]" class="onote">
          <Icon name="check-circle" :size="13" />{{ notes[o.id] }}
        </p>
      </article>
    </div>

    <div v-else class="empty oempty">
      <Icon name="package" :size="30" />
      <strong>该状态下暂无订单</strong>
      <span>换一个分类查看，或去商城挑些好物。</span>
      <RouterLink class="btn primary sm" to="/shop/list">去商城逛逛</RouterLink>
    </div>
  </div>
</template>

<style scoped lang="scss">
.ord {
  display: grid;
  gap: 14px;
}

.sec-head {
  margin-bottom: 2px;

  h1 {
    font-size: 22px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }

  p {
    margin-top: 4px;
    color: var(--ink-3);
    font-size: 13px;

    b {
      color: var(--ink);
      font-weight: 700;
    }
  }
}

.tabs {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;

  button {
    padding: 6px 16px;
    border: 1px solid var(--line);
    border-radius: var(--radius-pill);
    background: var(--surface);
    color: var(--ink-2);
    font-size: 13px;
    cursor: pointer;
    transition: color 0.2s, border-color 0.2s, background 0.2s;

    &:hover {
      border-color: var(--brand-line);
      color: var(--brand);
    }

    &.on {
      background: var(--brand);
      border-color: var(--brand);
      color: var(--on-brand);
      font-weight: 600;
    }
  }
}

.ord-list {
  display: grid;
  gap: 14px;
}

.ocard {
  padding: 16px 18px;
}

.oh {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--line);

  .shop {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    font-weight: 600;
    color: var(--ink);

    :deep(svg) {
      color: var(--brand);
    }

    &:hover {
      color: var(--brand);
    }
  }

  .ono {
    margin-left: auto;
    color: var(--ink-3);
    font-size: 12px;

    b {
      color: var(--ink-2);
      font-weight: 500;
    }
  }

  .otime {
    color: var(--ink-3);
    font-size: 12px;
  }
}

.oitems {
  display: grid;
  gap: 4px;
  padding: 8px 0;
}

.oitem {
  display: grid;
  grid-template-columns: 56px minmax(0, 1fr) 44px 88px;
  align-items: center;
  gap: 12px;
  padding: 8px 0;

  .thumb {
    display: block;
    width: 56px;
    height: 56px;
    border-radius: var(--radius-sm);
    overflow: hidden;
    background: var(--surface-3);

    img {
      width: 100%;
      height: 100%;
      object-fit: cover;
    }
  }

  .oname {
    font-size: 13.5px;
    line-height: 1.45;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;

    &:hover {
      color: var(--brand);
    }
  }

  .ospec {
    margin-top: 2px;
    color: var(--ink-3);
    font-size: 12px;
  }

  .oqty {
    text-align: right;
    color: var(--ink-2);
    font-size: 13px;
  }

  .oprice {
    text-align: right;
    font-size: 14px;
  }
}

.of {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding-top: 12px;
  border-top: 1px solid var(--line);

  .badge {
    padding: 2px 10px;
    border-radius: var(--radius-chip);
    font-size: 12.5px;
    font-weight: 600;

    &.trade {
      color: var(--trade);
      background: var(--trade-tint);
    }

    &.brand {
      color: var(--brand);
      background: var(--brand-tint);
    }

    &.muted {
      color: var(--ink-3);
      background: var(--surface-3);
    }
  }

  .ototal {
    color: var(--ink-2);
    font-size: 13px;

    .price {
      font-size: 16px;
    }
  }

  .oacts {
    display: flex;
    gap: 8px;
    margin-left: auto;
    flex-wrap: wrap;

    a.btn {
      display: inline-flex;
      align-items: center;
      justify-content: center;
    }
  }
}

.onote {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 10px;
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 12.5px;
}

.oempty {
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  background: var(--surface);
}

@media (max-width: 640px) {
  .oitem {
    grid-template-columns: 56px minmax(0, 1fr);
    grid-auto-rows: auto;

    .oqty {
      grid-row: 2;
      text-align: left;
      padding-left: 68px;
    }

    .oprice {
      grid-row: 1;
      grid-column: 2;
      text-align: right;
    }
  }

  .of .oacts {
    width: 100%;
    justify-content: flex-end;
  }
}
</style>
