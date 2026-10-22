<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { findOrder, statusLabel, orderItemsTotal } from '@/api/mock-user';
import { findListing } from '@/api/shop';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import { yuan } from '@/utils/format';
import type { OrderStatus } from '@/types/user';

useReveal();

const route = useRoute();
const cart = useCartStore();

const order = computed(() => findOrder(route.params.id as string));

const statusNote: Record<OrderStatus, string> = {
  pending_pay: '订单已提交，请在超时前完成付款，逾期将自动关闭。',
  pending_ship: '付款已完成，商家正在备货，出库后会更新物流。',
  pending_recv: '商品已出库并交由快递配送，签收前请核对商品。',
  completed: '交易已完成，可再次购买，售后入口在订单列表。',
  closed: '该订单已关闭，未产生实际扣款，可重新下单。',
};

const copied = ref('');
function copy(text: string, key: string) {
  try {
    navigator.clipboard?.writeText(text);
  } catch {
    /* 演示环境忽略剪贴板异常 */
  }
  copied.value = key;
  window.setTimeout(() => (copied.value === key && (copied.value = '')), 1600);
}

function maskNo(no: string) {
  const d = no.replace(/\s/g, '');
  return d.length <= 6 ? d : `${d.slice(0, 4)} **** ${d.slice(-4)}`;
}

const currentIdx = computed(() => {
  const t = order.value?.timeline ?? [];
  const i = t.findIndex((s) => !s.done);
  return i === -1 ? t.length - 1 : i;
});

const editing = ref(false);
const localRemark = ref('');
const remarkOverride = ref<string | null>(null);
const remarkView = computed(() => remarkOverride.value ?? order.value?.remark ?? '');

function openRemark() {
  localRemark.value = remarkView.value;
  editing.value = true;
}
function saveRemark() {
  remarkOverride.value = localRemark.value;
  editing.value = false;
  cart.toast = '备注已在本机演示中更新';
  window.setTimeout(() => (cart.toast = ''), 2200);
}

function reBuy() {
  order.value?.items.forEach((it) => {
    const p = findListing(it.id);
    if (p) cart.add(p, it.qty, it.specs);
  });
}

function invoice() {
  cart.toast = '发票为演示占位，不会真实开具';
  window.setTimeout(() => (cart.toast = ''), 2200);
}
</script>

<template>
  <div v-if="order" class="od">
    <nav class="crumbs" aria-label="面包屑">
      <RouterLink to="/user">个人中心</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink to="/user/orders">我的订单</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span class="num">{{ order.id }}</span>
    </nav>

    <section class="card od-block reveal" aria-labelledby="st-h">
      <header class="banner">
        <div>
          <p class="st-label" :class="order.status">{{ statusLabel[order.status] }}</p>
          <h1 id="st-h" class="st-note">{{ statusNote[order.status] }}</h1>
        </div>
        <p class="st-time">下单时间 {{ order.createdAt }}</p>
      </header>

      <ol class="track">
        <li
          v-for="(s, i) in order.timeline"
          :key="s.label"
          class="tstep"
          :class="{ done: s.done, current: i === currentIdx && !s.done }"
        >
          <span class="dot"></span>
          <p class="t-label">{{ s.label }}</p>
          <p class="t-time num"><em v-if="!s.done && s.time.startsWith('预计')">预计 </em>{{ s.time.replace(/^预计\s*/, '') }}</p>
        </li>
      </ol>
    </section>

    <section class="card od-block reveal" aria-labelledby="ex-h">
      <h2 id="ex-h">物流信息</h2>
      <div v-if="order.express" class="express">
        <div class="ex-top">
          <p><Icon name="truck" :size="15" />{{ order.express.company }} · {{ order.express.state }}</p>
          <p class="ex-no">
            运单号 <b class="num">{{ maskNo(order.express.no) }}</b>
            <button class="copy" type="button" :aria-label="`复制运单号 ${order.express.no}`" @click="copy(order.express.no, 'no')">
              <Icon :name="copied === 'no' ? 'check-circle' : 'file-text'" :size="13" />{{ copied === 'no' ? '已复制' : '复制' }}
            </button>
          </p>
          <p class="ex-eta">预计送达 {{ order.express.eta }}</p>
        </div>
        <ul class="ex-tracks">
          <li v-for="(t, i) in order.express.tracks" :key="i" class="hairline-top">
            <span class="tt num">{{ t.time }}</span>
            <span class="tl">{{ t.label }}</span>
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
          <tr v-for="it in order.items" :key="it.id + it.specs">
            <td class="g-name">
              <RouterLink class="g-thumb" :to="`/shop/product/${it.id}`" :aria-label="`查看 ${it.name}`">
                <img :src="it.image" :alt="it.imageAlt" loading="lazy" />
              </RouterLink>
              <span class="g-text">
                <RouterLink class="g-link" :to="`/shop/product/${it.id}`">{{ it.name }}</RouterLink>
                <em>{{ it.specs }}</em>
              </span>
            </td>
            <td class="num">¥{{ yuan(it.price) }}</td>
            <td class="num">×{{ it.qty }}</td>
            <td class="num price"><i class="sym">¥</i>{{ yuan(it.price * it.qty) }}</td>
          </tr>
        </tbody>
      </table>
      <p class="goods-sum">商品合计 <span class="price num"><i class="sym">¥</i>{{ yuan(orderItemsTotal(order.items)) }}</span></p>
    </section>

    <section class="card od-block reveal" aria-labelledby="amt-h">
      <h2 id="amt-h">金额明细</h2>
      <dl class="amounts">
        <div><dt>商品总额</dt><dd class="num">¥{{ yuan(order.goodsTotal) }}</dd></div>
        <div><dt>优惠</dt><dd class="num cut">−¥{{ yuan(order.discount) }}</dd></div>
        <div><dt>运费</dt><dd class="num">{{ order.freight === 0 ? '免运费' : `¥${yuan(order.freight)}` }}</dd></div>
        <div class="total"><dt>实付款</dt><dd class="price num"><i class="sym">¥</i>{{ yuan(order.payTotal) }}</dd></div>
      </dl>
    </section>

    <section class="card od-block reveal" aria-labelledby="info-h">
      <h2 id="info-h">订单信息</h2>
      <dl class="dlist">
        <div>
          <dt>订单编号</dt>
          <dd class="num">
            {{ order.id }}
            <button class="copy" type="button" :aria-label="`复制订单编号 ${order.id}`" @click="copy(order.id, 'id')">
              <Icon :name="copied === 'id' ? 'check-circle' : 'file-text'" :size="13" />{{ copied === 'id' ? '已复制' : '复制' }}
            </button>
          </dd>
        </div>
        <div><dt>下单时间</dt><dd>{{ order.createdAt }}</dd></div>
        <div><dt>支付方式</dt><dd>{{ order.payMethod }}</dd></div>
        <div><dt>收货地址</dt><dd>{{ order.addressSummary }}</dd></div>
        <div><dt>发票</dt><dd>{{ order.invoice ?? '未开具' }}</dd></div>
        <div class="remark">
          <dt>备注</dt>
          <dd>
            <span v-if="!editing">{{ remarkView || '无' }}</span>
            <div v-else class="remark-edit">
              <input v-model="localRemark" type="text" maxlength="60" aria-label="修改订单备注" />
              <button class="btn primary sm" type="button" @click="saveRemark">保存</button>
              <button class="btn ghost sm" type="button" @click="editing = false">取消</button>
            </div>
            <button v-if="!editing" class="copy" type="button" @click="openRemark">修改</button>
          </dd>
        </div>
      </dl>
    </section>

    <section class="od-acts reveal">
      <button class="btn primary" type="button" @click="reBuy">再次购买</button>
      <button class="btn ghost" type="button" @click="invoice">
        {{ order.invoice ? '查看发票' : '申请开票' }}
      </button>
      <button class="btn ghost" type="button" disabled>
        联系客服<span class="act-note">客服时间 9:00 至 21:00</span>
      </button>
      <RouterLink class="btn ghost" to="/user/orders">返回订单列表</RouterLink>
    </section>
  </div>

  <div v-else class="card od-404">
    <Icon name="warning-circle" :size="32" />
    <strong>找不到该订单</strong>
    <p>订单编号可能已失效，请返回订单列表确认。</p>
    <div class="e-acts">
      <RouterLink class="btn primary sm" to="/user/orders">回订单列表</RouterLink>
      <RouterLink class="btn ghost sm" to="/shop/list">去商城</RouterLink>
    </div>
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

  .tstep + .tstep .dot {
    /* keep dots aligned */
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
        width: 96px;
        color: var(--ink-3);
        font-size: 12px;
      }

      .tl {
        color: var(--ink-2);
        font-size: 13px;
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

  dd .cut {
    color: var(--trade);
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
  gap: 10px;
  flex-wrap: wrap;

  .act-note {
    margin-left: 6px;
    font-size: 11.5px;
    opacity: 0.85;
  }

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
}
</style>
