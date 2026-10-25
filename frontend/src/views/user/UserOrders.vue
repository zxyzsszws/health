<script setup lang="ts">
/**
 * 我的订单（§4.2.8 / §4.2.9 / §4.2.11）。
 *
 * 全部走服务端：列表 `GET /shop/order-main`（服务端分页 + 状态筛选），tab 角标走
 * `/status-count`（一次 GROUP BY），动作按钮**只读 `order.actions`**——状态机在服务端，
 * 前端不再 `if (status === ...)` 猜哪些按钮可用（§8.2）。
 *
 * 「立即付款」是演示链路：`prepay` 建支付单 → `mock-notify` 走真实回调路径（金额校验 +
 * `uk_out_trade_no` 幂等）。`HAIWU_MOCK_PAY_ENABLED=false` 时后端拒绝，此时提示里会带原因。
 */
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import {
  mockNotify,
  orderCancel,
  orderConfirmReceipt,
  orderList,
  orderRemindShip,
  orderStatusCount,
  prepay,
} from '@/api/shop-api';
import { imageFor } from '@/api/shop-assets';
import { errorMessage } from '@/api/http';
import { useCartStore } from '@/stores/cart';
import { useUserStore } from '@/stores/user';
import { useReveal } from '@/composables/useReveal';
import { num, yuan } from '@/utils/format';
import type {
  OrderCardItemVO,
  OrderCardListVO,
  OrderStatus,
  OrderStatusCountVO,
} from '@/types/shop-api';

useReveal();

const route = useRoute();
const router = useRouter();
const cart = useCartStore();
const user = useUserStore();

const TABS = [
  { key: 'all', label: '全部' },
  { key: 'pending_pay', label: '待付款' },
  { key: 'pending_ship', label: '待发货' },
  { key: 'pending_recv', label: '待收货' },
  { key: 'completed', label: '已完成' },
  { key: 'closed', label: '已关闭' },
] as const;

type TabKey = (typeof TABS)[number]['key'];

const STATUS_LABEL: Record<OrderStatus, string> = {
  pending_pay: '待付款',
  pending_ship: '待发货',
  pending_recv: '待收货',
  completed: '已完成',
  closed: '已关闭',
};

/** tab 只认白名单里的 key，URL 上的脏值回落到「全部」。 */
const active = computed<TabKey>(() => {
  const q = String(route.query.status ?? '');
  return TABS.some((t) => t.key === q) ? (q as TabKey) : 'all';
});

/* ---------- tab 角标（§4.2.9） ---------- */
const counts = ref<OrderStatusCountVO | null>(null);

async function loadCounts() {
  try {
    counts.value = await orderStatusCount();
  } catch {
    // 角标是增强信息，失败时退化成「不显示数字」，不打断列表
    counts.value = null;
  }
}

function countOf(key: TabKey): number | null {
  const c = counts.value;
  if (!c) return null;
  switch (key) {
    case 'all':
      return c.all;
    case 'pending_pay':
      return c.pendingPay;
    case 'pending_ship':
      return c.pendingShip;
    case 'pending_recv':
      return c.pendingRecv;
    case 'completed':
      return c.completed;
    case 'closed':
      return c.closed;
    default:
      return null;
  }
}

/* ---------- 列表（服务端分页，`page` 从 1 开始） ---------- */
const PAGE_SIZE = 10;

const orders = ref<OrderCardListVO[]>([]);
const total = ref(0);
const page = ref(1);
const loading = ref(false);
const loadingMore = ref(false);
const error = ref('');
/** 请求序号：切 tab 过快时丢弃旧响应，避免旧列表盖掉新列表。 */
let seq = 0;

async function load(reset = true) {
  const mine = ++seq;
  const target = reset ? 1 : page.value + 1;
  if (reset) {
    loading.value = true;
    orders.value = [];
    total.value = 0;
  } else {
    loadingMore.value = true;
  }
  error.value = '';
  try {
    const result = await orderList(active.value, target, PAGE_SIZE);
    if (mine !== seq) return;
    page.value = result.page;
    total.value = num(result.total);
    orders.value = reset ? result.records : [...orders.value, ...result.records];
  } catch (e) {
    if (mine !== seq) return;
    error.value = errorMessage(e);
    if (reset) {
      orders.value = [];
      total.value = 0;
    }
  } finally {
    if (mine === seq) {
      loading.value = false;
      loadingMore.value = false;
    }
  }
}

const hasMore = computed(() => orders.value.length < total.value);

function goTab(key: TabKey) {
  if (key === active.value) return;
  void router.push(key === 'all' ? '/user/orders' : { path: '/user/orders', query: { status: key } });
}

watch(active, () => void load(), { immediate: true });
onMounted(loadCounts);

/* ---------- 动作（§4.2.11）：按钮可用性只看 `actions` ---------- */
const busyId = ref('');
const confirmId = ref('');

async function run(
  o: OrderCardListVO,
  task: () => Promise<void>,
  done: string
) {
  if (busyId.value) return;
  busyId.value = o.id;
  try {
    await task();
    cart.notify(done);
    await Promise.all([load(), loadCounts()]);
    // 确认收货的积分经 MQ 异步发放（P5），返回时还没到账；
    // 后台补拉身份概要，让顶栏积分自己更新，不阻塞列表刷新。
    void refreshPointsLater();
  } catch (e) {
    cart.notify(errorMessage(e));
  } finally {
    busyId.value = '';
  }
}

/** 与订单详情同口径：3s 后拉一次，未变再补一次（消费通常 1s 内完成）。 */
async function refreshPointsLater() {
  for (const delay of [3000, 3000]) {
    await new Promise((resolve) => setTimeout(resolve, delay));
    await user.refreshProfile();
  }
}

async function pay(o: OrderCardListVO) {
  await run(
    o,
    async () => {
      await prepay(o.id, 'wechat', 0);
      await mockNotify(o.id);
    },
    '支付已完成'
  );
}

function askCancel(o: OrderCardListVO) {
  confirmId.value = o.id;
}

function doCancel(o: OrderCardListVO) {
  confirmId.value = '';
  void run(
    o,
    () => orderCancel(o.id, { code: 'user_cancel', text: '用户主动取消' }),
    '订单已取消，库存已回补'
  );
}

function remind(o: OrderCardListVO) {
  void run(o, () => orderRemindShip(o.id), '已提醒商家发货');
}

function confirmRecv(o: OrderCardListVO) {
  void run(o, () => orderConfirmReceipt(o.id), '已确认收货，积分稍后到账');
}

/** 再次购买：按订单行的 `skuId` + 数量原样加购（§4.2.5 入参是 skuId，不是商品对象）。 */
async function reBuy(o: OrderCardListVO) {
  if (!o.items.length) return;
  let ok = 0;
  for (const it of o.items) {
    if (await cart.add(it.skuId, it.quantity)) ok += 1;
  }
  if (ok) void router.push({ name: 'cart' });
}

function review(o: OrderCardListVO) {
  cart.notify(`${o.orderNo} 的商品评价功能本期未开通（8208）`);
}

function badgeClass(s: OrderStatus) {
  if (s === 'pending_pay') return 'trade';
  if (s === 'pending_ship' || s === 'pending_recv') return 'brand';
  return 'muted';
}

const activeLabel = computed(() => TABS.find((t) => t.key === active.value)?.label ?? '');

/** 列表项没有 `skuCode`（只有 `coverFileId` + `imageAlt`），按 alt 反查本地素材。 */
function itemImage(it: OrderCardItemVO) {
  return imageFor(null, it.imageAlt, it.coverFileId);
}
</script>

<template>
  <div class="ord">
    <div class="sec-head">
      <div>
        <h1>我的订单</h1>
        <p>
          共 <b class="num">{{ total }}</b> 笔订单{{ active === 'all' ? '' : `（${activeLabel}）` }}。
        </p>
      </div>
    </div>

    <div class="tabs" role="tablist" aria-label="订单状态">
      <button
        v-for="t in TABS"
        :key="t.key"
        type="button"
        role="tab"
        :aria-selected="active === t.key"
        :class="{ on: active === t.key }"
        @click="goTab(t.key)"
      >
        {{ t.label }}
        <span v-if="countOf(t.key)" class="tab-n num">{{ countOf(t.key) }}</span>
      </button>
    </div>

    <p v-if="error" class="load-error" role="alert">
      <Icon name="warning-circle" :size="14" />{{ error }}
      <button class="lnk" type="button" @click="load()">重试</button>
    </p>

    <div v-if="loading" class="empty oempty" aria-busy="true">
      <Icon name="arrows-clockwise" :size="26" />
      <span>正在加载订单…</span>
    </div>

    <div v-else-if="orders.length" class="ord-list">
      <article v-for="o in orders" :key="o.id" class="card ocard reveal">
        <header class="oh">
          <RouterLink class="shop" :to="`/shop/brand/${o.shopId}`">
            <Icon name="storefront" :size="15" />
            <span>{{ o.shopName }}</span>
          </RouterLink>
          <span class="ono">订单号 <b class="num">{{ o.orderNo }}</b></span>
          <span class="otime">{{ o.createdAt }}</span>
        </header>

        <ul class="oitems">
          <li v-for="it in o.items" :key="it.skuId" class="oitem">
            <span class="thumb">
              <img :src="itemImage(it)" :alt="it.imageAlt" loading="lazy" />
            </span>
            <div class="oinfo">
              <p class="oname">{{ it.name }}</p>
              <p class="ospec">{{ it.specText }}</p>
            </div>
            <p class="oqty num">×{{ it.quantity }}</p>
            <p class="oprice price num"><i class="sym">¥</i>{{ yuan(it.unitPrice) }}</p>
          </li>
        </ul>

        <footer class="of">
          <span class="badge" :class="badgeClass(o.status)">{{ STATUS_LABEL[o.status] }}</span>
          <p class="ototal">
            实付 <span class="price num"><i class="sym">¥</i>{{ yuan(o.payAmount) }}</span>
            <em class="okinds">共 {{ o.totalQuantity }} 件 / {{ o.itemKinds }} 种</em>
          </p>
          <div class="oacts">
            <RouterLink class="btn ghost sm" :to="`/user/orders/${o.id}`">订单详情</RouterLink>

            <template v-if="confirmId === o.id">
              <span class="confirm-tip">确定取消该订单？</span>
              <button class="btn ghost sm" type="button" @click="confirmId = ''">再想想</button>
              <button class="btn primary sm" type="button" :disabled="!!busyId" @click="doCancel(o)">
                确认取消
              </button>
            </template>
            <template v-else>
              <button
                v-if="o.actions?.canCancel"
                class="btn ghost sm"
                type="button"
                :disabled="!!busyId"
                @click="askCancel(o)"
              >
                取消订单
              </button>
              <button
                v-if="o.actions?.canPay"
                class="btn primary sm"
                type="button"
                :disabled="!!busyId"
                @click="pay(o)"
              >
                {{ busyId === o.id ? '支付中…' : '立即付款' }}
              </button>
              <button
                v-if="o.actions?.canRemindShip"
                class="btn ghost sm"
                type="button"
                :disabled="!!busyId"
                @click="remind(o)"
              >
                提醒发货
              </button>
              <RouterLink
                v-if="o.status === 'pending_recv'"
                class="btn ghost sm"
                :to="`/user/orders/${o.id}`"
              >
                查看物流
              </RouterLink>
              <button
                v-if="o.actions?.canConfirm"
                class="btn primary sm"
                type="button"
                :disabled="!!busyId"
                @click="confirmRecv(o)"
              >
                确认收货
              </button>
              <template v-if="o.status === 'completed'">
                <button class="btn ghost sm" type="button" @click="review(o)">写评价</button>
                <button class="btn primary sm" type="button" @click="reBuy(o)">再次购买</button>
              </template>
            </template>
          </div>
        </footer>

        <p v-if="o.status === 'pending_pay' && o.payDeadlineAt" class="onote">
          <Icon name="warning-circle" :size="13" />请在 {{ o.payDeadlineAt }} 前完成付款，逾期自动关单并回补库存。
        </p>
      </article>

      <button
        v-if="hasMore"
        class="btn ghost more-btn"
        type="button"
        :disabled="loadingMore"
        @click="load(false)"
      >
        {{ loadingMore ? '正在加载…' : `加载更多（${orders.length} / ${total}）` }}
      </button>
    </div>

    <div v-else class="empty oempty">
      <Icon name="package" :size="30" />
      <strong>{{ active === 'all' ? '还没有订单' : '该状态下暂无订单' }}</strong>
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
    display: inline-flex;
    align-items: center;
    gap: 5px;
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

      .tab-n {
        background: rgba(255, 255, 255, 0.22);
        color: var(--on-brand);
      }
    }
  }

  .tab-n {
    padding: 0 6px;
    border-radius: var(--radius-pill);
    background: var(--surface-3);
    color: var(--ink-3);
    font-size: 11px;
    line-height: 16px;
  }
}

.load-error {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--trade);
  font-size: 12.5px;

  .lnk {
    border: 0;
    background: none;
    color: var(--brand);
    font-size: 12.5px;
    text-decoration: underline;
    cursor: pointer;
  }
}

.ord-list {
  display: grid;
  gap: 14px;
}

.more-btn {
  justify-self: center;
  min-width: 180px;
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

    .okinds {
      margin-left: 8px;
      font-style: normal;
      color: var(--ink-3);
      font-size: 11.5px;
    }
  }

  .oacts {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-left: auto;
    flex-wrap: wrap;

    a.btn {
      display: inline-flex;
      align-items: center;
      justify-content: center;
    }

    .confirm-tip {
      color: var(--trade);
      font-size: 12.5px;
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
