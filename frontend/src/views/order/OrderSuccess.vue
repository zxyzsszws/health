<script setup lang="ts">
import { computed, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { allListings, findListing } from '@/api/shop';
import { orders } from '@/api/mock-user';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import type { OrderItem } from '@/types/user';
import { yuan } from '@/utils/format';

const cart = useCartStore();
useReveal();

interface Snapshot {
  orderNo: string;
  createdAt: string;
  items: OrderItem[];
  payTotal: number;
  goodsTotal?: number;
  discount?: number;
  pointsOff?: number;
  freight?: number;
  address?: string;
  deliverySlot?: string;
  invoice?: string;
  remark?: string;
}

interface OrderView {
  orderNo: string;
  createdAt: string;
  items: OrderItem[];
  goodsTotal: number;
  discount: number;
  pointsOff: number;
  freight: number;
  payTotal: number;
  address: string;
  slot: string;
  invoice: string;
  remark: string;
  payMethod: string;
  eta: string;
  example: boolean;
  progressTo: string | { path: string; query: Record<string, string> };
}

function etaOf(createdAt: string, slot: string): string {
  const d = new Date(createdAt.replace(' ', 'T'));
  if (Number.isNaN(d.getTime())) return `以物流信息为准，时段 ${slot}`;
  d.setDate(d.getDate() + 2);
  return `${d.getMonth() + 1} 月 ${d.getDate()} 日 ${slot}`;
}

function readSnapshot(): Snapshot | null {
  let raw: string | null = null;
  try {
    raw = sessionStorage.getItem('haiwu-last-order');
  } catch {
    return null;
  }
  if (!raw) return null;
  try {
    const value = JSON.parse(raw) as Snapshot;
    if (!value || typeof value !== 'object' || !Array.isArray(value.items) || !value.items.length) return null;
    if (typeof value.orderNo !== 'string' || typeof value.createdAt !== 'string') return null;
    if (typeof value.payTotal !== 'number') return null;
    return value;
  } catch {
    return null;
  }
}

const snapshot = readSnapshot();
const example = snapshot ? null : orders[2] ?? null;

const view = computed<OrderView | null>(() => {
  if (snapshot) {
    const slotText = snapshot.deliverySlot || '以物流派送时段为准';
    return {
      orderNo: snapshot.orderNo,
      createdAt: snapshot.createdAt,
      items: snapshot.items,
      goodsTotal: snapshot.goodsTotal ?? 0,
      discount: snapshot.discount ?? 0,
      pointsOff: snapshot.pointsOff ?? 0,
      freight: snapshot.freight ?? 0,
      payTotal: snapshot.payTotal,
      address: snapshot.address || '收货信息待补充',
      slot: slotText,
      invoice: snapshot.invoice || '不需要发票',
      remark: snapshot.remark || '',
      payMethod: '在线支付，演示环境不产生真实扣款',
      eta: etaOf(snapshot.createdAt, slotText),
      example: false,
      progressTo: { path: '/user/orders', query: { status: 'pending_ship' } },
    };
  }
  if (example) {
    const slotText = '以物流派送时段为准';
    return {
      orderNo: example.id,
      createdAt: example.createdAt,
      items: example.items,
      goodsTotal: example.goodsTotal,
      discount: example.discount,
      pointsOff: 0,
      freight: example.freight,
      payTotal: example.payTotal,
      address: example.addressSummary,
      slot: slotText,
      invoice: example.invoice ?? '不需要发票',
      remark: example.remark ?? '',
      payMethod: example.payMethod,
      eta: example.express ? `预计 ${example.express.eta}` : etaOf(example.createdAt, slotText),
      example: true,
      progressTo: `/user/orders/${example.id}`,
    };
  }
  return null;
});

const copied = ref('');

function showToast(message: string) {
  cart.toast = message;
  window.setTimeout(() => (cart.toast = ''), 2200);
}

async function copyOrderNo() {
  const text = view.value?.orderNo ?? '';
  if (!text) return;
  try {
    if (!navigator.clipboard) throw new Error('clipboard 不可用');
    await navigator.clipboard.writeText(text);
    copied.value = '订单号已复制';
    window.setTimeout(() => (copied.value = ''), 2200);
  } catch {
    showToast('复制失败，请手动选择');
  }
}

const boughtIds = computed(() => (view.value?.items ?? []).map((i) => i.id));

const recos = computed(() => {
  const cats = new Set(
    boughtIds.value.map((id) => findListing(id)?.category).filter((c): c is string => Boolean(c))
  );
  const same = allListings.filter((p) => !boughtIds.value.includes(p.id) && cats.has(p.category));
  const others = allListings.filter((p) => !boughtIds.value.includes(p.id) && !cats.has(p.category));
  return [...same, ...others].slice(0, 4);
});

const nextRows = [
  {
    label: '随访提醒',
    line: '按调理节奏提醒记录，可在健康档案查看趋势',
    icon: 'heartbeat',
    to: '/health',
  },
  {
    label: '舌象复测',
    line: '两周后复拍一张，对比体质倾向变化',
    icon: 'scan',
    to: '/ai/tongue',
  },
];
</script>

<template>
  <div class="container done-page">
    <nav class="crumbs">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink to="/cart">购物车</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>下单结果</span>
    </nav>

    <section class="card steps-card reveal">
      <ol class="steps">
        <li class="step is-done">
          <RouterLink to="/cart">
            <span class="dot"><em class="n">1</em><i class="tick"></i></span>
            <span class="s-label">购物车</span>
          </RouterLink>
          <Icon name="caret-right" :size="12" class="s-arrow" />
        </li>
        <li class="step is-done">
          <RouterLink to="/checkout">
            <span class="dot"><em class="n">2</em><i class="tick"></i></span>
            <span class="s-label">核对订单</span>
          </RouterLink>
          <Icon name="caret-right" :size="12" class="s-arrow" />
        </li>
        <li class="step is-done">
          <span class="dot"><em class="n">3</em><i class="tick"></i></span>
          <span class="s-label">支付</span>
          <Icon name="caret-right" :size="12" class="s-arrow" />
        </li>
        <li class="step is-now" aria-current="step">
          <span class="dot"><em class="n">4</em><i class="tick"></i></span>
          <span class="s-label">支付完成</span>
        </li>
      </ol>
      <p class="steps-mini">支付完成（4/4）</p>
    </section>

    <div v-if="!view" class="card empty-card reveal">
      <div class="empty">
        <Icon name="warning-circle" :size="30" />
        <strong>没有可展示的订单</strong>
        <span>本单快照已失效，示例订单也暂时读不到，先去购物车结算一笔。</span>
        <div class="empty-act">
          <RouterLink to="/cart" class="btn primary sm">回购物车</RouterLink>
          <RouterLink to="/shop" class="btn ghost sm">去逛商城</RouterLink>
        </div>
      </div>
    </div>

    <div v-else class="done-body">
      <section class="card panel reveal">
        <div class="p-top">
          <span class="p-badge"><Icon name="check-circle" :size="30" /></span>
          <div class="p-title">
            <h1>下单成功</h1>
            <p>
              {{ view.example ? '当前显示的是示例订单数据' : '订单已进入备货队列，出库后会推送消息' }}
            </p>
          </div>
          <p class="p-pay">
            实付金额
            <b class="price num"><i class="sym">¥</i>{{ yuan(view.payTotal) }}</b>
          </p>
        </div>

        <dl class="p-rows">
          <div class="row-no">
            <dt>订单号</dt>
            <dd>
              <span class="num code">{{ view.orderNo }}</span>
              <button class="btn ghost sm" type="button" @click="copyOrderNo">复制</button>
              <span v-if="copied" class="copied" role="status">{{ copied }}</span>
            </dd>
          </div>
          <div>
            <dt>下单时间</dt>
            <dd class="num">{{ view.createdAt }}</dd>
          </div>
          <div>
            <dt>预计送达</dt>
            <dd>{{ view.eta }}</dd>
          </div>
          <div>
            <dt>收货信息</dt>
            <dd>{{ view.address }}</dd>
          </div>
          <div>
            <dt>支付方式</dt>
            <dd>{{ view.payMethod }}</dd>
          </div>
          <div>
            <dt>配送时段</dt>
            <dd>{{ view.slot }}</dd>
          </div>
          <div>
            <dt>发票</dt>
            <dd>{{ view.invoice }}</dd>
          </div>
          <div>
            <dt>备注</dt>
            <dd>{{ view.remark || '无' }}</dd>
          </div>
        </dl>

        <ul class="p-amount">
          <li>
            <span>商品总额</span>
            <b class="num">¥{{ yuan(view.goodsTotal) }}</b>
          </li>
          <li>
            <span>优惠券</span>
            <b class="num off">−¥{{ yuan(view.discount) }}</b>
          </li>
          <li>
            <span>积分抵扣</span>
            <b class="num off">−¥{{ yuan(view.pointsOff) }}</b>
          </li>
          <li>
            <span>运费</span>
            <b class="num">{{ view.freight ? `¥${yuan(view.freight)}` : '免运费' }}</b>
          </li>
        </ul>
        <p class="p-fine">健康数据仅本机可读，演示环境不产生真实订单</p>
      </section>

      <section class="card block reveal">
        <header class="b-head">
          <h2><Icon name="package" :size="16" /> 已购清单</h2>
          <p class="b-count">共 <b class="num">{{ view.items.reduce((s, i) => s + i.qty, 0) }}</b> 件</p>
        </header>
        <ul class="items">
          <li v-for="i in view.items" :key="i.id" class="item">
            <RouterLink :to="`/shop/product/${i.id}`" class="i-img">
              <img :src="i.image" :alt="i.imageAlt" loading="lazy" />
            </RouterLink>
            <div class="i-info">
              <h3>
                <RouterLink :to="`/shop/product/${i.id}`">{{ i.name }}</RouterLink>
              </h3>
              <p class="i-specs">{{ i.specs }}</p>
            </div>
            <p class="i-qty num">× {{ i.qty }}</p>
            <p class="price num"><i class="sym">¥</i>{{ yuan(i.price) }}</p>
          </li>
        </ul>
      </section>

      <section class="card block reveal">
        <header class="b-head">
          <h2><Icon name="calendar-check" :size="16" /> 接下来</h2>
        </header>
        <div class="next">
          <RouterLink v-for="r in nextRows" :key="r.label" :to="r.to" class="n-row">
            <span class="n-icon"><Icon :name="r.icon" :size="17" /></span>
            <span class="n-text">
              <strong>{{ r.label }}</strong>
              <em>{{ r.line }}</em>
            </span>
            <Icon name="arrow-right" :size="14" class="n-arrow" />
          </RouterLink>
          <RouterLink :to="view.progressTo" class="n-row">
            <span class="n-icon"><Icon name="truck" :size="17" /></span>
            <span class="n-text">
              <strong>查看订单进度</strong>
              <em>出库、运输与签收节点都在订单详情里</em>
            </span>
            <Icon name="arrow-right" :size="14" class="n-arrow" />
          </RouterLink>
        </div>
      </section>

      <section class="guess reveal">
        <header class="sec-head">
          <div>
            <h2>搭配着买</h2>
            <p>按本单类目推荐，可与下次结算一起凑单</p>
          </div>
          <RouterLink to="/shop/list" class="more">
            全部商品 <Icon name="arrow-right" :size="13" />
          </RouterLink>
        </header>
        <div v-if="recos.length" class="grid">
          <ProductCard v-for="p in recos" :key="p.id" :product="p" />
        </div>
        <p v-else class="no-reco">示例商品都已在本单里，暂时没有可推荐的新品。</p>
      </section>
    </div>
  </div>
</template>

<style scoped lang="scss">
.done-page {
  display: grid;
  gap: 16px;
}

.crumbs {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--ink-3);
  font-size: 12.5px;

  a:hover {
    color: var(--brand);
  }

  :deep(svg) {
    width: 10px;
  }
}

/* ---------- 步骤条 ---------- */
.steps-card {
  padding: 14px 18px;
}

.steps {
  display: flex;
  align-items: center;
  gap: 10px;

  li {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  a,
  li > span:last-child {
    display: inline-flex;
    align-items: center;
    gap: 8px;
  }
}

.dot {
  display: grid;
  place-items: center;
  width: 22px;
  height: 22px;
  border-radius: var(--radius-pill);
  border: 1.5px solid var(--line-2);
  background: var(--surface);
  color: var(--ink-3);
  font-size: 12px;

  .n {
    font-style: normal;
    font-family: var(--font-num);
  }

  .tick {
    display: none;
  }
}

.s-label {
  font-size: 13.5px;
  color: var(--ink-3);
}

.s-arrow {
  color: var(--line-2);
}

.is-done {
  .dot {
    background: var(--brand);
    border-color: var(--brand);

    .n {
      display: none;
    }

    .tick {
      display: block;
      width: 5px;
      height: 9px;
      border-right: 2px solid var(--on-brand);
      border-bottom: 2px solid var(--on-brand);
      transform: rotate(45deg) translate(-1px, -1px);
    }
  }

  .s-label {
    color: var(--ink-2);
  }

  a:hover .s-label {
    color: var(--brand);
  }
}

.is-now {
  .dot {
    background: var(--brand);
    border-color: var(--brand);
    color: var(--on-brand);
  }

  .s-label {
    color: var(--brand);
    font-weight: 700;
  }
}

.steps-mini {
  display: none;
  color: var(--brand);
  font-size: 13px;
  font-weight: 600;
}

/* ---------- 布局 ---------- */
.done-body {
  display: grid;
  gap: 14px;
}

.panel {
  padding: 20px;
  display: grid;
  gap: 16px;
}

.p-top {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}

.p-badge {
  display: grid;
  place-items: center;
  width: 52px;
  height: 52px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--brand-line);
  background: var(--brand-tint);
  color: var(--brand);
}

.p-title {
  display: grid;
  gap: 2px;

  h1 {
    font-size: 24px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }

  p {
    color: var(--ink-3);
    font-size: 12.5px;
  }
}

.p-pay {
  margin-left: auto;
  display: flex;
  align-items: baseline;
  gap: 8px;
  color: var(--ink-2);
  font-size: 13px;

  .price {
    font-size: 28px;
  }
}

.p-rows {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 20px;
  padding-top: 16px;
  border-top: 1px solid var(--line);

  div {
    display: flex;
    align-items: baseline;
    gap: 10px;
  }

  dt {
    flex: none;
    width: 72px;
    color: var(--ink-3);
    font-size: 12.5px;
  }

  dd {
    margin: 0;
    color: var(--ink);
    font-size: 13px;
    line-height: 1.6;
  }
}

.row-no {
  dd {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
  }

  .code {
    font-size: 15px;
    font-weight: 600;
  }

  .copied {
    color: var(--brand);
    font-size: 11.5px;
  }
}

.p-amount {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 26px;
  padding: 12px 16px;
  border-radius: var(--radius-card);
  background: var(--surface-2);

  li {
    display: flex;
    align-items: baseline;
    gap: 7px;
    color: var(--ink-3);
    font-size: 12px;

    b {
      color: var(--ink);
      font-weight: 600;
      font-size: 13px;

      &.off {
        color: var(--trade);
      }
    }
  }
}

.p-fine {
  color: var(--ink-3);
  font-size: 11px;
}

.block {
  padding: 18px 20px;
  display: grid;
  gap: 12px;
}

.b-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;

  h2 {
    display: flex;
    align-items: center;
    gap: 7px;
    font-size: 15px;
    font-weight: 700;

    :deep(svg) {
      color: var(--brand);
    }
  }

  .b-count {
    color: var(--ink-3);
    font-size: 12.5px;

    b {
      color: var(--ink);
    }
  }
}

.items {
  display: grid;
  gap: 10px;
}

.item {
  display: grid;
  grid-template-columns: 56px minmax(0, 1fr) 62px 96px;
  align-items: center;
  gap: 12px;

  & + .item {
    padding-top: 10px;
    border-top: 1px dashed var(--line);
  }

  .price {
    text-align: right;
    font-size: 14px;
  }
}

.i-img {
  display: block;
  width: 56px;
  height: 56px;
  border-radius: var(--radius-card);
  background: var(--surface-3);
  overflow: hidden;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.i-info {
  min-width: 0;

  h3 {
    font-size: 13.5px;
    font-weight: 600;
    line-height: 1.45;

    a:hover {
      color: var(--brand);
    }
  }

  .i-specs {
    margin-top: 2px;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.i-qty {
  color: var(--ink-3);
  font-size: 12.5px;
  text-align: right;
}

/* ---------- 接下来 ---------- */
.next {
  display: grid;
}

.n-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 13px 2px;
  color: var(--ink);
  transition: color 0.2s, background 0.2s;

  & + .n-row {
    border-top: 1px solid var(--line);
  }

  &:hover {
    color: var(--brand);
  }

  &:hover .n-icon {
    border-color: var(--brand-line);
    background: var(--brand-tint);
  }
}

.n-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 34px;
  height: 34px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  color: var(--brand);
  transition: border-color 0.2s, background 0.2s;
}

.n-text {
  display: grid;
  min-width: 0;

  strong {
    font-size: 13.5px;
    font-weight: 600;
  }

  em {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.n-arrow {
  margin-left: auto;
  flex: none;
  color: var(--ink-3);
}

/* ---------- 推荐 ---------- */
.guess .more {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--ink-3);
  font-size: 12.5px;

  &:hover {
    color: var(--brand);
  }
}

.grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  align-items: start;
}

.no-reco {
  padding: 18px;
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  color: var(--ink-3);
  font-size: 12.5px;
}

.empty-card {
  padding: 12px;

  .empty span {
    max-width: 40ch;
  }

  :deep(svg) {
    color: var(--brand);
  }
}

.empty-act {
  display: flex;
  gap: 10px;
}

/* ---------- 响应式 ---------- */
@media (max-width: 900px) {
  .grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .p-rows {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .steps {
    display: none;
  }

  .steps-mini {
    display: block;
  }

  .panel {
    padding: 16px;
  }

  .p-pay {
    margin-left: 0;
  }

  .item {
    grid-template-columns: 56px minmax(0, 1fr) 84px;

    .i-qty {
      text-align: left;
    }
  }
}

@media (max-width: 460px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
