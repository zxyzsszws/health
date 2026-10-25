<script setup lang="ts">
/**
 * 下单结果（§4.5.2 create 之后、§4.6 支付之后）。
 *
 * 与 mock 时代的差异：**没有 `sessionStorage` 快照**，也没有「示例订单兜底」。页面只认
 * `?id=<orderId>`，用 `GET /shop/order-main/{id}` 读真实订单；支付态由
 * `GET /shop/payment/{orderId}` 给出（§4.6.2）。没有 id 或订单不属于当前用户时显示空态，
 * 不再拿 mock 订单假装「下单成功」。
 */
import { computed, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { orderDetail, paymentStatus, recommend } from '@/api/shop-api';
import { imageFor } from '@/api/shop-assets';
import { errorMessage } from '@/api/http';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import { num, yuan } from '@/utils/format';
import type { OrderDetailVO, PaymentStatusVO, ProductCardVO } from '@/types/shop-api';

const route = useRoute();
const cart = useCartStore();
useReveal();

const id = computed(() => String(route.query.id ?? ''));

const order = ref<OrderDetailVO | null>(null);
const payment = ref<PaymentStatusVO | null>(null);
const loading = ref(true);
const error = ref('');

async function load() {
  if (!id.value) {
    order.value = null;
    loading.value = false;
    error.value = '';
    return;
  }
  loading.value = true;
  error.value = '';
  try {
    const [detail, pay] = await Promise.all([
      orderDetail(id.value),
      paymentStatus(id.value).catch(() => null),
    ]);
    order.value = detail;
    payment.value = pay;
  } catch (e) {
    order.value = null;
    error.value = errorMessage(e);
  } finally {
    loading.value = false;
  }
}

watch(id, () => void load(), { immediate: true });

/* ---------- 金额：全部来自 ORDER_MAIN 的快照（服务端算好的） ---------- */
const paid = computed(
  () => payment.value?.status === 'success' || order.value?.status !== 'pending_pay'
);

/**
 * 「预计送达」只认物流给出的 ETA；配送时段单独一行（`配送时段`），
 * 不要再把 `deliverySlot` 拼进来——那会让两行显示同一句话。
 */
const eta = computed(() => {
  const o = order.value;
  if (!o) return '以物流信息为准';
  if (o.express?.eta) return o.express.eta;
  return '出库后按物流更新';
});

const addressText = computed(() => {
  const r = order.value?.receiver;
  if (!r) return '收货信息待补充';
  const phone = r.phone.length > 7 ? `${r.phone.slice(0, 3)}****${r.phone.slice(-4)}` : r.phone;
  return `${r.name} ${phone} · ${r.regionText} ${r.detail}`;
});

/**
 * 支付方式只从订单详情的 `payment` 块取（`PaymentStatusVO` 没有 `payType` 字段，
 * 它是轮询状态用的轻量结构）。支付单还没建出来时给中性文案。
 */
const payMethod = computed(() => {
  const p = order.value?.payment ?? null;
  if (!p) return '在线支付';
  const label: Record<string, string> = {
    wechat: '微信支付',
    alipay: '支付宝',
    huabei: '花呗',
    balance: '余额支付',
  };
  const terms = p.installmentTerms > 0 ? ` · ${p.installmentTerms} 期` : '';
  return `${label[p.payType] ?? p.payType}${terms}`;
});

const invoiceText = computed(() => {
  const inv = order.value?.invoice;
  if (!inv) return '不需要发票';
  return `${inv.titleType === 'company' ? '企业' : '个人'} · ${inv.title}`;
});

const copied = ref('');

function showToast(message: string) {
  cart.notify(message);
}

async function copyOrderNo() {
  const text = order.value?.orderNo ?? '';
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

/* ---------- 搭配推荐：服务端推荐位，剔掉本单商品 ---------- */
const recos = ref<ProductCardVO[]>([]);

async function loadRecos() {
  try {
    const list = await recommend(12);
    const bought = new Set((order.value?.items ?? []).map((i) => i.productId));
    recos.value = list.filter((p) => !bought.has(p.id)).slice(0, 4);
  } catch {
    recos.value = [];
  }
}

watch(order, () => {
  if (order.value) void loadRecos();
});

const nextRows = [
  {
    label: '健康档案',
    line: '下单后仍可继续记录体征，前往档案查看趋势',
    icon: 'heartbeat',
    to: '/health',
  },
  {
    label: '体质自评',
    line: '按问卷结果查看调理建议，供日常参考',
    icon: 'scan',
    to: '/health/assessment',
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
        <li class="step" :class="paid ? 'is-done' : 'is-now'">
          <span class="dot"><em class="n">3</em><i class="tick"></i></span>
          <span class="s-label">支付</span>
          <Icon name="caret-right" :size="12" class="s-arrow" />
        </li>
        <li class="step" :class="paid ? 'is-now' : 'is-next'" :aria-current="paid ? 'step' : undefined">
          <span class="dot"><em class="n">4</em><i class="tick"></i></span>
          <span class="s-label">支付完成</span>
        </li>
      </ol>
      <p class="steps-mini">{{ paid ? '支付完成（4/4）' : '待支付（3/4）' }}</p>
    </section>

    <div v-if="loading" class="card empty-card reveal" aria-busy="true">
      <div class="empty">
        <Icon name="arrows-clockwise" :size="28" />
        <span>正在读取订单…</span>
      </div>
    </div>

    <div v-else-if="!order" class="card empty-card reveal">
      <div class="empty">
        <Icon name="warning-circle" :size="30" />
        <strong>{{ error || '没有可展示的订单' }}</strong>
        <span>下单结果页需要订单 id（`?id=`）。没有 id 时不会伪造订单，请从结算页重新下单。</span>
        <div class="empty-act">
          <RouterLink to="/cart" class="btn primary sm">回购物车</RouterLink>
          <RouterLink to="/user/orders" class="btn ghost sm">我的订单</RouterLink>
        </div>
      </div>
    </div>

    <div v-else class="done-body">
      <section class="card panel reveal">
        <div class="p-top">
          <span class="p-badge"><Icon name="check-circle" :size="30" /></span>
          <div class="p-title">
            <h1>{{ paid ? '下单成功，支付已完成' : '下单成功，待支付' }}</h1>
            <p>
              {{
                paid
                  ? '订单已进入备货队列，出库后会推送消息'
                  : `订单已创建，请在 ${order.payDeadlineAt ?? '超时前'} 前完成支付，逾期自动关闭`
              }}
            </p>
          </div>
          <p class="p-pay">
            实付金额
            <b class="price num"><i class="sym">¥</i>{{ yuan(order.payAmount) }}</b>
          </p>
        </div>

        <dl class="p-rows">
          <div class="row-no">
            <dt>订单号</dt>
            <dd>
              <span class="num code">{{ order.orderNo }}</span>
              <button class="btn ghost sm" type="button" @click="copyOrderNo">复制</button>
              <span v-if="copied" class="copied" role="status">{{ copied }}</span>
            </dd>
          </div>
          <div>
            <dt>下单时间</dt>
            <dd class="num">{{ order.createdAt }}</dd>
          </div>
          <div>
            <dt>预计送达</dt>
            <dd>{{ eta }}</dd>
          </div>
          <div>
            <dt>收货信息</dt>
            <dd>{{ addressText }}</dd>
          </div>
          <div>
            <dt>支付方式</dt>
            <dd>{{ payMethod }}</dd>
          </div>
          <div>
            <dt>配送时段</dt>
            <dd>{{ order.deliverySlot || '以物流派送时段为准' }}</dd>
          </div>
          <div>
            <dt>发票</dt>
            <dd>{{ invoiceText }}（仅登记抬头，开票流程未开放）</dd>
          </div>
          <div>
            <dt>备注</dt>
            <dd>{{ order.remark || '无' }}</dd>
          </div>
        </dl>

        <ul class="p-amount">
          <li>
            <span>商品总额</span>
            <b class="num">¥{{ yuan(order.goodsAmount) }}</b>
          </li>
          <li v-if="num(order.discountAmount) > 0">
            <span>优惠</span>
            <b class="num off">−¥{{ yuan(order.discountAmount) }}</b>
          </li>
          <li v-if="num(order.pointDeductAmount) > 0">
            <span>积分抵扣</span>
            <b class="num off">−¥{{ yuan(order.pointDeductAmount) }}</b>
          </li>
          <li>
            <span>运费</span>
            <b class="num">{{ num(order.freightAmount) > 0 ? `¥${yuan(order.freightAmount)}` : '免运费' }}</b>
          </li>
        </ul>
        <p class="p-fine">
          以上金额取自订单落库快照（`ORDER_MAIN`），与支付流水一致
          <template v-if="payment?.payNo"> · 支付流水 {{ payment.payNo }}</template>
        </p>
      </section>

      <section class="card block reveal">
        <header class="b-head">
          <h2><Icon name="package" :size="16" /> 已购清单</h2>
          <p class="b-count">共 <b class="num">{{ order.totalQuantity }}</b> 件</p>
        </header>
        <ul class="items">
          <li v-for="i in order.items" :key="i.skuId" class="item">
            <RouterLink :to="`/shop/product/${i.productId}`" class="i-img">
              <img :src="imageFor(i.skuCode, i.imageAlt, i.coverFileId)" :alt="i.imageAlt || i.name" loading="lazy" />
            </RouterLink>
            <div class="i-info">
              <h3>
                <RouterLink :to="`/shop/product/${i.productId}`">{{ i.name }}</RouterLink>
              </h3>
              <p class="i-specs">{{ i.specText }}</p>
            </div>
            <p class="i-qty num">× {{ i.quantity }}</p>
            <p class="price num"><i class="sym">¥</i>{{ yuan(i.unitPrice) }}</p>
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
          <RouterLink :to="`/user/orders/${order.id}`" class="n-row">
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
            <p>来自服务端推荐位，可与下次结算一起凑单</p>
          </div>
          <RouterLink to="/shop/list" class="more">
            全部商品 <Icon name="arrow-right" :size="13" />
          </RouterLink>
        </header>
        <div v-if="recos.length" class="grid">
          <ProductCard v-for="p in recos" :key="p.id" :product="p" />
        </div>
        <p v-else class="no-reco">推荐位暂无可展示的商品。</p>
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

/* 尚未到达的步骤：保留序号、整体降到最弱，避免和 `.is-now` 抢视觉焦点 */
.is-next {
  .dot {
    background: var(--surface-2);
    border-color: var(--line);
    color: var(--ink-3);
  }

  .s-label {
    color: var(--ink-3);
    font-weight: 400;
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
