<script setup lang="ts">
/**
 * 订单详情（§4.2.10 / §4.2.11）。
 *
 * 全部字段来自 `GET /shop/order-main/{id}`：`receiver.phone` 已在服务端脱敏（§1.10），
 * 时间轴是服务端下发的 `timeline[]`（`nodeCode` / `nodeLabel` / `happenedAt` / `isDone` /
 * `sortOrder`），前端**不再本地拼节点**；动作可用性只读 `order.actions`。
 *
 * 三个动作接口都返回 `data: null`，所以统一「动作 → 重拉详情」——只有一条真相来源。
 */
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import {
  mockNotify,
  orderCancel,
  orderConfirmReceipt,
  orderDetail,
  orderRemindShip,
  orderUpdateRemark,
  prepay,
} from '@/api/shop-api';
import { imageFor } from '@/api/shop-assets';
import { errorMessage } from '@/api/http';
import { useCartStore } from '@/stores/cart';
import { useUserStore } from '@/stores/user';
import { useReveal } from '@/composables/useReveal';
import { confirmAction } from '@/composables/useConfirm';
import { num, yuan } from '@/utils/format';
import type { OrderDetailVO, OrderStatus, TimelineNodeVO } from '@/types/shop-api';

useReveal();

const route = useRoute();
const router = useRouter();
const cart = useCartStore();
const user = useUserStore();

const id = computed(() => String(route.params.id ?? ''));

const order = ref<OrderDetailVO | null>(null);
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
    order.value = await orderDetail(id.value);
  } catch (e) {
    order.value = null;
    error.value = errorMessage(e);
  } finally {
    loading.value = false;
  }
}

watch(id, () => void load(), { immediate: true });

/* ---------- 文案映射（只做展示，不参与状态判断） ---------- */
const STATUS_LABEL: Record<OrderStatus, string> = {
  pending_pay: '待付款',
  pending_ship: '待发货',
  pending_recv: '待收货',
  completed: '已完成',
  closed: '已关闭',
};

const STATUS_NOTE: Record<OrderStatus, string> = {
  pending_pay: '订单已提交，请在超时前完成付款，逾期将自动关闭。',
  pending_ship: '付款已完成，商家正在备货，出库后会更新物流。',
  pending_recv: '商品已出库并交由快递配送，签收前请核对商品。',
  completed: '交易已完成，可再次购买。',
  closed: '该订单已关闭，未产生实际扣款，可重新下单。',
};

const PAY_TYPE_LABEL: Record<string, string> = {
  wechat: '微信支付',
  alipay: '支付宝',
  huabei: '花呗',
  balance: '余额支付',
};

const DELIVERY_LABEL: Record<string, string> = {
  express: '普通快递',
  morning: '次晨达',
  pickup: '门店自提',
};

const statusLabel = computed(() =>
  order.value ? STATUS_LABEL[order.value.status] ?? order.value.status : ''
);
const statusNote = computed(() => {
  const o = order.value;
  if (!o) return '';
  if (o.status === 'closed' && o.cancelReason) return `该订单已关闭：${o.cancelReason}`;
  return STATUS_NOTE[o.status] ?? '';
});

/* ---------- 时间轴：服务端按 `sortOrder` 排好，`isDone=false` 的即是当前待办 ---------- */
const timeline = computed<TimelineNodeVO[]>(() => order.value?.timeline ?? []);
const currentIdx = computed(() => {
  const i = timeline.value.findIndex((n) => !n.isDone);
  return i === -1 ? timeline.value.length - 1 : i;
});

function nodeTime(n: TimelineNodeVO) {
  return n.happenedAt ?? '待完成';
}

/* ---------- 复制 ---------- */
const copied = ref('');
function copy(text: string, key: string) {
  try {
    void navigator.clipboard?.writeText(text);
  } catch {
    /* 剪贴板不可用时静默失败，按钮仍会短暂显示「已复制」 */
  }
  copied.value = key;
  window.setTimeout(() => {
    if (copied.value === key) copied.value = '';
  }, 1600);
}

/** 运单号脱敏展示（`SF 3017882641` → `SF30 **** 2641`）。 */
function maskNo(no: string) {
  const d = no.replace(/\s/g, '');
  return d.length <= 6 ? d : `${d.slice(0, 4)} **** ${d.slice(-4)}`;
}

/* ---------- 备注（§4.2.11，仅 `pending_pay` / `pending_ship` 可改） ---------- */
const editing = ref(false);
const localRemark = ref('');
const remarkBusy = ref(false);
const canEditRemark = computed(
  () => order.value?.status === 'pending_pay' || order.value?.status === 'pending_ship'
);

function openRemark() {
  localRemark.value = order.value?.remark ?? '';
  editing.value = true;
}

async function saveRemark() {
  if (!order.value || remarkBusy.value) return;
  remarkBusy.value = true;
  try {
    await orderUpdateRemark(order.value.id, localRemark.value.trim());
    editing.value = false;
    cart.notify('备注已更新');
    await load();
  } catch (e) {
    cart.notify(errorMessage(e));
  } finally {
    remarkBusy.value = false;
  }
}

/* ---------- 动作 ---------- */
const busy = ref('');

async function run(task: () => Promise<void>, done: string) {
  if (busy.value) return;
  busy.value = 'act';
  try {
    await task();
    cart.notify(done);
    await load();
    // 确认收货的积分是经 RabbitMQ 异步发放的（P5），接口返回时还没到账。
    // 这里不阻塞 UI，后台等一拍再拉身份概要，让右上角的积分自己更新。
    void refreshPointsLater();
  } catch (e) {
    cart.notify(errorMessage(e));
  } finally {
    busy.value = '';
  }
}

/**
 * 异步积分到账后的刷新：3s 后拉一次，未变再等 3s 补一次。
 *
 * <p>为什么是两次而不是轮询：消费链路是 shop 发消息 → broker → user 消费 → 写积分，
 * 本地空载通常 1s 内完成，首次 3s 已覆盖绝大多数情况；补一次是为了容忍 broker 慢启动。
 * 再往后没到账说明进了补偿扫描，那时刷新意义不大（页面重进会重新拉）。
 */
async function refreshPointsLater() {
  for (const delay of [3000, 3000]) {
    await new Promise((resolve) => setTimeout(resolve, delay));
    await user.refreshProfile();
  }
}

function pay() {
  const o = order.value;
  if (!o) return;
  void (async () => {
    const ok = await confirmAction({
      title: '确认支付这笔订单？',
      body: `订单 ${o.orderNo}，应付 ¥${yuan(o.payAmount)}。`,
      detail: '当前为开发联调环境，走模拟支付渠道，不会真实扣款。',
      confirmText: '模拟支付',
    });
    if (!ok) return;
    await run(async () => {
      await prepay(o.id, 'wechat', 0);
      await mockNotify(o.id);
    }, '支付已完成');
  })();
}

function doCancel() {
  const o = order.value;
  if (!o) return;
  void (async () => {
    const ok = await confirmAction({
      title: '取消这笔订单？',
      body: `订单 ${o.orderNo}，实付 ¥${yuan(o.payAmount)}。`,
      detail: '取消后库存与已抵扣积分将回补，订单不可恢复。',
      confirmText: '取消订单',
      danger: true,
    });
    if (!ok) return;
    await run(
      () => orderCancel(o.id, { code: 'user_cancel', text: '用户主动取消' }),
      '订单已取消，库存已回补'
    );
  })();
}

function remind() {
  const o = order.value;
  if (!o) return;
  void run(() => orderRemindShip(o.id), '已提醒商家发货');
}

function confirmRecv() {
  const o = order.value;
  if (!o) return;
  void (async () => {
    const ok = await confirmAction({
      title: '确认已收到商品？',
      body: `订单 ${o.orderNo}，共 ${o.items.reduce((sum, it) => sum + it.quantity, 0)} 件。`,
      detail: '确认收货后订单完结，积分将在结算完成后到账；如商品有问题请先联系商家。',
      confirmText: '确认收货',
    });
    if (!ok) return;
    await run(() => orderConfirmReceipt(o.id), '已确认收货，积分稍后到账');
  })();
}

/** 再次购买：按 `skuId` + 数量原样加购（§4.2.5 入参是 skuId）。 */
async function reBuy() {
  const o = order.value;
  if (!o?.items.length) return;
  let ok = 0;
  for (const it of o.items) {
    if (await cart.add(it.skuId, it.quantity)) ok += 1;
  }
  if (ok) void router.push({ name: 'cart' });
}

function review() {
  cart.notify('商品评价功能本期未开通（8208）');
}

function invoiceTip() {
  cart.notify('发票抬头为下单时快照，开票流程本期未开通');
}

/* ---------- 派生展示 ---------- */
const addressText = computed(() => {
  const r = order.value?.receiver;
  if (!r) return '—';
  return `${r.name} ${r.phone} · ${r.regionText}${r.detail}`;
});

const payMethodText = computed(() => {
  const p = order.value?.payment;
  if (!p) return order.value?.status === 'closed' ? '未支付' : '未支付';
  const base = PAY_TYPE_LABEL[p.payType] ?? p.payType;
  return p.installmentTerms > 0 ? `${base} ${p.installmentTerms} 期` : base;
});

const invoiceText = computed(() => {
  const inv = order.value?.invoice;
  if (!inv) return '未开具';
  return `${inv.titleType === 'company' ? '企业' : '个人'} · ${inv.title}`;
});

const itemsTotal = computed(() =>
  (order.value?.items ?? []).reduce((s, it) => s + num(it.unitPrice) * it.quantity, 0)
);

function itemImage(skuCode: string | null, imageAlt: string, fileId?: string | null) {
  return imageFor(skuCode, imageAlt, fileId);
}
</script>

<template>
  <div v-if="loading" class="card od-404" aria-busy="true">
    <Icon name="arrows-clockwise" :size="30" />
    <strong>正在加载订单…</strong>
  </div>

  <div v-else-if="!order" class="card od-404">
    <Icon name="warning-circle" :size="32" />
    <strong>找不到该订单</strong>
    <p>{{ error || '订单编号可能已失效，请返回订单列表确认。' }}</p>
    <div class="e-acts">
      <RouterLink class="btn primary sm" to="/user/orders">回订单列表</RouterLink>
      <button v-if="error" class="btn ghost sm" type="button" @click="load()">重试</button>
    </div>
  </div>

  <div v-else class="od">
    <nav class="crumbs" aria-label="面包屑">
      <RouterLink to="/user">个人中心</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink to="/user/orders">我的订单</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span class="num">{{ order.orderNo }}</span>
    </nav>

    <section class="card od-block reveal" aria-labelledby="st-h">
      <header class="banner">
        <div>
          <p class="st-label" :class="order.status">{{ statusLabel }}</p>
          <h1 id="st-h" class="st-note">{{ statusNote }}</h1>
          <p v-if="order.status === 'pending_pay' && order.payDeadlineAt" class="st-deadline">
            付款截止 <b class="num">{{ order.payDeadlineAt }}</b>
          </p>
        </div>
        <p class="st-time">下单时间 {{ order.createdAt }}</p>
      </header>

      <ol v-if="timeline.length" class="track">
        <li
          v-for="(n, i) in timeline"
          :key="n.nodeCode + n.sortOrder"
          class="tstep"
          :class="{ done: n.isDone, current: i === currentIdx && !n.isDone }"
        >
          <span class="dot"></span>
          <p class="t-label">{{ n.nodeLabel }}</p>
          <p class="t-time num">{{ nodeTime(n) }}</p>
        </li>
      </ol>
    </section>

    <section class="card od-block reveal" aria-labelledby="ex-h">
      <h2 id="ex-h">物流信息</h2>
      <div v-if="order.express" class="express">
        <div class="ex-top">
          <p>
            <Icon name="truck" :size="15" />{{ order.express.company }} · {{ order.express.state }}
          </p>
          <p class="ex-no">
            运单号 <b class="num">{{ maskNo(order.express.no) }}</b>
            <button
              class="copy"
              type="button"
              :aria-label="`复制运单号 ${order.express.no}`"
              @click="copy(order.express.no, 'no')"
            >
              <Icon :name="copied === 'no' ? 'check-circle' : 'file-text'" :size="13" />{{
                copied === 'no' ? '已复制' : '复制'
              }}
            </button>
          </p>
          <p v-if="order.express.eta" class="ex-eta">预计送达 {{ order.express.eta }}</p>
        </div>
        <ul v-if="order.express.tracks.length" class="ex-tracks">
          <li v-for="(t, i) in order.express.tracks" :key="i" class="hairline-top">
            <span class="tt num">{{ t.time }}</span>
            <span class="tl">
              {{ t.label }}<template v-if="t.city"><em class="tc"> · {{ t.city }}</em></template>
            </span>
          </li>
        </ul>
      </div>
      <p v-else class="muted">该订单尚未产生物流信息</p>
    </section>

    <section class="card od-block reveal" aria-labelledby="goods-h">
      <h2 id="goods-h">商品清单</h2>
      <table class="goods">
        <thead>
          <tr>
            <th scope="col">商品</th>
            <th scope="col">单价</th>
            <th scope="col">数量</th>
            <th scope="col">小计</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="it in order.items" :key="it.skuId">
            <td class="g-name">
              <RouterLink
                class="g-thumb"
                :to="`/shop/product/${it.productId}`"
                :aria-label="`查看 ${it.name}`"
              >
                <img :src="itemImage(it.skuCode, it.imageAlt, it.coverFileId)" :alt="it.imageAlt" loading="lazy" />
              </RouterLink>
              <span class="g-text">
                <RouterLink class="g-link" :to="`/shop/product/${it.productId}`">
                  {{ it.name }}
                </RouterLink>
                <em>{{ it.specText }}</em>
              </span>
            </td>
            <td class="num">¥{{ yuan(it.unitPrice) }}</td>
            <td class="num">×{{ it.quantity }}</td>
            <td class="num price"><i class="sym">¥</i>{{ yuan(it.subtotal) }}</td>
          </tr>
        </tbody>
      </table>
      <p class="goods-sum">
        商品合计
        <span class="price num"><i class="sym">¥</i>{{ yuan(itemsTotal) }}</span>
      </p>
    </section>

    <section class="card od-block reveal" aria-labelledby="amt-h">
      <h2 id="amt-h">金额明细</h2>
      <dl class="amounts">
        <div><dt>商品总额</dt><dd class="num">¥{{ yuan(order.goodsAmount) }}</dd></div>
        <div v-if="num(order.discountAmount) > 0">
          <dt>优惠</dt><dd class="num cut">−¥{{ yuan(order.discountAmount) }}</dd>
        </div>
        <div v-if="num(order.pointDeductAmount) > 0">
          <dt>积分抵扣（{{ order.usedPoints }} 分）</dt>
          <dd class="num cut">−¥{{ yuan(order.pointDeductAmount) }}</dd>
        </div>
        <div>
          <dt>运费</dt>
          <dd class="num">{{ num(order.freightAmount) === 0 ? '免运费' : `¥${yuan(order.freightAmount)}` }}</dd>
        </div>
        <div class="total">
          <dt>实付款</dt>
          <dd class="price num"><i class="sym">¥</i>{{ yuan(order.payAmount) }}</dd>
        </div>
      </dl>
    </section>

    <section class="card od-block reveal" aria-labelledby="info-h">
      <h2 id="info-h">订单信息</h2>
      <dl class="dlist">
        <div>
          <dt>订单编号</dt>
          <dd class="num">
            {{ order.orderNo }}
            <button
              class="copy"
              type="button"
              :aria-label="`复制订单编号 ${order.orderNo}`"
              @click="copy(order.orderNo, 'id')"
            >
              <Icon :name="copied === 'id' ? 'check-circle' : 'file-text'" :size="13" />{{
                copied === 'id' ? '已复制' : '复制'
              }}
            </button>
          </dd>
        </div>
        <div><dt>下单时间</dt><dd>{{ order.createdAt }}</dd></div>
        <div><dt>支付方式</dt><dd>{{ payMethodText }}</dd></div>
        <div v-if="order.paidAt"><dt>支付时间</dt><dd>{{ order.paidAt }}</dd></div>
        <div>
          <dt>配送方式</dt>
          <dd>
            {{ order.deliveryType ? DELIVERY_LABEL[order.deliveryType] ?? order.deliveryType : '—' }}
            <template v-if="order.deliverySlot"> · {{ order.deliverySlot }}</template>
          </dd>
        </div>
        <div><dt>收货地址</dt><dd>{{ addressText }}</dd></div>
        <div><dt>发票</dt><dd>{{ invoiceText }}</dd></div>
        <div class="remark">
          <dt>备注</dt>
          <dd>
            <span v-if="!editing">{{ order.remark || '无' }}</span>
            <div v-else class="remark-edit">
              <input
                v-model="localRemark"
                type="text"
                maxlength="60"
                aria-label="修改订单备注"
                placeholder="最多 60 字"
              />
              <button class="btn primary sm" type="button" :disabled="remarkBusy" @click="saveRemark">
                {{ remarkBusy ? '保存中…' : '保存' }}
              </button>
              <button class="btn ghost sm" type="button" @click="editing = false">取消</button>
            </div>
            <button
              v-if="!editing && canEditRemark"
              class="copy"
              type="button"
              @click="openRemark"
            >
              修改
            </button>
          </dd>
        </div>
      </dl>
    </section>

    <section class="od-acts reveal">
      <button
        v-if="order.actions?.canPay"
        class="btn primary"
        type="button"
        :disabled="!!busy"
        @click="pay"
      >
        {{ busy ? '处理中…' : '立即付款' }}
      </button>
      <button
        v-if="order.actions?.canCancel"
        class="btn ghost"
        type="button"
        :disabled="!!busy"
        @click="doCancel"
      >
        取消订单
      </button>
      <button
        v-if="order.actions?.canRemindShip"
        class="btn ghost"
        type="button"
        :disabled="!!busy"
        @click="remind"
      >
        提醒发货
      </button>
      <button
        v-if="order.actions?.canConfirm"
        class="btn primary"
        type="button"
        :disabled="!!busy"
        @click="confirmRecv"
      >
        确认收货
      </button>
      <button
        v-if="order.status === 'completed'"
        class="btn ghost"
        type="button"
        @click="review"
      >
        写评价
      </button>
      <button class="btn ghost" type="button" @click="reBuy">再次购买</button>
      <button v-if="order.invoice" class="btn ghost" type="button" @click="invoiceTip">
        查看发票
      </button>
      <RouterLink class="btn ghost" to="/user/orders">返回订单列表</RouterLink>
    </section>
  </div>
</template>

<style scoped lang="scss">
.od {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 14px;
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

  .num {
    color: var(--ink-2);
  }

  :deep(svg) {
    width: 10px;
  }
}

.od-block {
  padding: 18px 20px;

  h2 {
    margin-bottom: 14px;
    font-size: 16px;
    font-weight: 700;
  }
}

.banner {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;

  .st-label {
    display: inline-block;
    padding: 2px 12px;
    border-radius: var(--radius-chip);
    font-size: 13px;
    font-weight: 700;

    &.pending_pay {
      color: var(--trade);
      background: var(--trade-tint);
    }

    &.pending_ship,
    &.pending_recv {
      color: var(--brand);
      background: var(--brand-tint);
    }

    &.completed,
    &.closed {
      color: var(--ink-3);
      background: var(--surface-3);
    }
  }

  .st-note {
    margin-top: 10px;
    font-size: 17px;
    font-weight: 700;
    letter-spacing: -0.01em;
    max-width: 60ch;
    line-height: 1.5;
  }

  .st-deadline {
    margin-top: 4px;
    color: var(--trade);
    font-size: 12.5px;

    b {
      font-weight: 600;
    }
  }

  .st-time {
    color: var(--ink-3);
    font-size: 12.5px;
  }
}

.track {
  display: flex;
  gap: 6px;
  margin-top: 18px;
  padding-top: 18px;
  border-top: 1px solid var(--line);
  overflow-x: auto;

  .tstep {
    position: relative;
    flex: 1;
    min-width: 64px;
    padding-top: 16px;
    text-align: center;

    &::before {
      content: '';
      position: absolute;
      top: 6px;
      left: 0;
      right: 100%;
      height: 2px;
      background: var(--line);
    }

    .dot {
      position: absolute;
      top: 0;
      left: 50%;
      transform: translateX(-50%);
      width: 12px;
      height: 12px;
      border-radius: 50%;
      background: var(--line);
      border: 2px solid var(--surface);
    }

    .t-label {
      font-size: 12.5px;
      color: var(--ink-3);
    }

    .t-time {
      margin-top: 2px;
      font-size: 11px;
      color: var(--ink-3);
    }

    &.done {
      .dot {
        background: var(--brand);
      }

      .t-label {
        color: var(--ink-2);
      }
    }

    &.current {
      .dot {
        background: var(--brand);
        box-shadow: 0 0 0 3px var(--brand-tint);
      }

      .t-label {
        color: var(--brand);
        font-weight: 700;
      }

      .t-time {
        color: var(--brand);
      }
    }
  }

  .tstep.done::after,
  .tstep.current::after {
    content: '';
    position: absolute;
    top: 6px;
    left: 50%;
    width: 100%;
    height: 2px;
    background: var(--brand);
  }
}

.express {
  .ex-top {
    display: grid;
    gap: 6px;
    font-size: 13px;
    color: var(--ink-2);

    p {
      display: flex;
      align-items: center;
      gap: 6px;
    }

    :deep(svg) {
      color: var(--brand);
    }

    .ex-no b {
      color: var(--ink);
      font-weight: 600;
    }

    .ex-eta {
      color: var(--ink-3);
    }
  }

  .ex-tracks {
    margin-top: 14px;
    display: grid;

    li {
      display: flex;
      gap: 14px;
      padding: 10px 0;

      .tt {
        flex: none;
        width: 132px;
        color: var(--ink-3);
        font-size: 12px;
      }

      .tl {
        color: var(--ink-2);
        font-size: 13px;

        .tc {
          font-style: normal;
          color: var(--ink-3);
        }
      }

      &:first-child .tl {
        color: var(--brand);
        font-weight: 600;
      }
    }
  }
}

.muted {
  color: var(--ink-3);
  font-size: 13px;
}

.copy {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: 8px;
  padding: 1px 8px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  background: none;
  color: var(--ink-2);
  font-size: 11.5px;
  cursor: pointer;

  &:hover {
    border-color: var(--brand);
    color: var(--brand);
  }
}

.goods {
  width: 100%;
  border-collapse: collapse;

  th {
    text-align: left;
    padding: 0 8px 10px;
    color: var(--ink-3);
    font-size: 12px;
    font-weight: 500;

    &:nth-child(n + 2) {
      text-align: right;
    }
  }

  td {
    padding: 12px 8px;
    border-top: 1px solid var(--line);
    font-size: 13px;
    vertical-align: middle;

    &:nth-child(n + 2) {
      text-align: right;
    }
  }

  .g-name {
    display: flex;
    align-items: center;
    gap: 12px;
    text-align: left;
  }

  .g-thumb {
    width: 48px;
    height: 48px;
    border-radius: var(--radius-sm);
    overflow: hidden;
    background: var(--surface-3);
    flex: none;

    img {
      width: 100%;
      height: 100%;
      object-fit: cover;
    }
  }

  .g-text {
    display: grid;

    .g-link {
      font-size: 13.5px;

      &:hover {
        color: var(--brand);
      }
    }

    em {
      font-style: normal;
      color: var(--ink-3);
      font-size: 12px;
    }
  }
}

.goods-sum {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  text-align: right;
  color: var(--ink-2);
  font-size: 13px;

  .price {
    font-size: 16px;
    margin-left: 8px;
  }
}

.amounts {
  display: grid;
  gap: 8px;
  font-size: 13.5px;

  > div {
    display: flex;
    justify-content: space-between;
    gap: 16px;
  }

  dt {
    color: var(--ink-2);
  }

  .cut {
    color: var(--trade);
  }

  .total {
    padding-top: 10px;
    border-top: 1px solid var(--line);

    dt {
      font-weight: 700;
      color: var(--ink);
    }

    dd .price {
      font-size: 22px;
    }
  }
}

.dlist {
  display: grid;
  gap: 2px;

  > div {
    display: flex;
    gap: 16px;
    padding: 9px 0;
    border-top: 1px solid var(--line);
    font-size: 13px;
  }

  > div:first-child {
    border-top: 0;
  }

  dt {
    flex: none;
    width: 84px;
    color: var(--ink-3);
  }

  dd {
    min-width: 0;
    color: var(--ink);
    word-break: break-word;
  }

  .remark dd {
    display: flex;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;
  }

  .remark-edit {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;

    input {
      height: 32px;
      min-width: 200px;
      padding: 0 10px;
      border: 1px solid var(--line-2);
      border-radius: var(--radius-pill);
      background: var(--surface);
    }
  }
}

.od-acts {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;

  .btn {
    cursor: pointer;
  }

  .btn:disabled {
    cursor: not-allowed;
    opacity: 0.6;
  }
}

.od-404 {
  display: grid;
  justify-items: center;
  gap: 10px;
  padding: 48px 20px;
  text-align: center;
  color: var(--ink-3);

  :deep(svg) {
    color: var(--trade);
  }

  strong {
    color: var(--ink);
    font-size: 17px;
  }

  .e-acts {
    display: flex;
    gap: 10px;
    margin-top: 6px;
  }
}

@media (max-width: 640px) {
  .dlist dt {
    width: 72px;
  }

  .goods th:nth-child(3),
  .goods td:nth-child(3) {
    display: none;
  }

  .express .ex-tracks li .tt {
    width: 84px;
  }
}
</style>
