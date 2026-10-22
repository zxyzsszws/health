<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { listAddresses } from '@/api/user-api';
import { errorMessage } from '@/api/http';
import { useCartStore } from '@/stores/cart';
import { useUserStore } from '@/stores/user';
import { useConfigStore } from '@/stores/config';
import { useReveal } from '@/composables/useReveal';
import type { AddressVO } from '@/types/api';
import { maskPhone, yuan } from '@/utils/format';

const cart = useCartStore();
const user = useUserStore();
const config = useConfigStore();
const router = useRouter();
useReveal();

function round2(v: number) {
  return Math.round(v * 100) / 100;
}

function pad(n: number) {
  return String(n).padStart(2, '0');
}

/* ---------- 收货地址（GET /user/address） ---------- */
const list = ref<AddressVO[]>([]);
const addressId = ref('');
const addressLoading = ref(false);
const addressError = ref('');
const address = computed(() => list.value.find((a) => a.id === addressId.value) ?? null);

async function loadAddresses() {
  addressLoading.value = true;
  addressError.value = '';
  try {
    list.value = await listAddresses();
    const preferred = list.value.find((a) => a.isDefault) ?? list.value[0];
    if (!addressId.value || !list.value.some((a) => a.id === addressId.value)) {
      addressId.value = preferred?.id ?? '';
    }
  } catch (error) {
    addressError.value = errorMessage(error);
  } finally {
    addressLoading.value = false;
  }
}

onMounted(() => {
  void loadAddresses();
  void config.ensureLoaded();
});

/* ---------- 商品清单 ---------- */
const listOpen = ref(true);
const buyGroups = computed(() =>
  cart.groups
    .map((g) => ({ ...g, lines: g.lines.filter((l) => l.selected) }))
    .filter((g) => g.lines.length)
);

/* ---------- 配送 ---------- */
const delivery = ref<'express' | 'morning' | 'pickup'>('express');
const slots = ['今日 18-20 时', '明日 9-13 时', '明日 18-21 时'];
const slot = ref(slots[0]);

/* ---------- 发票 ---------- */
type InvoiceKind = 'none' | 'personal' | 'company';
const invoiceKind = ref<InvoiceKind>('none');
const company = ref({ name: '', taxNo: '' });
const companyTouched = ref(false);

const companyErrors = computed(() => {
  const e: Record<string, string> = {};
  if (invoiceKind.value !== 'company') return e;
  if (!company.value.name.trim()) e.name = '请填写单位名称';
  if (!/^[A-Za-z0-9]{15,20}$/.test(company.value.taxNo.trim())) e.taxNo = '纳税人识别号为 15 至 20 位数字或字母';
  return e;
});

const invoiceText = computed(() => {
  if (invoiceKind.value === 'personal') return '电子普通发票 · 个人';
  if (invoiceKind.value === 'company') return `电子普通发票 · ${company.value.name.trim() || '待补抬头'}`;
  return '不需要发票';
});

/* ---------- 积分抵扣 ---------- */
// 门槛与上限取自 SYS_CONFIG（points_deduct_min_points / points_deduct_max_amount），不再写死 200/2
const pointsNeed = computed(() => config.pointsDeductMinPoints);
const pointsValue = computed(() => config.pointsDeductMaxAmount);

const freight = computed(() => cart.freight);
const payableBeforePoints = computed(() => cart.payTotal);
const pointsEnough = computed(() => user.points >= pointsNeed.value);
const pointsDisabled = computed(() => payableBeforePoints.value <= 0 || !pointsEnough.value);
const pointsNote = computed(() => {
  if (payableBeforePoints.value <= 0) return '当前实付为 0，积分抵扣暂不可用。';
  if (!pointsEnough.value) return `积分不足 ${pointsNeed.value}，当前 ${user.points} 分，无法抵扣。`;
  return '';
});
const pointsOn = ref(false);
const pointsOff = computed(() =>
  pointsOn.value && !pointsDisabled.value ? round2(Math.min(pointsValue.value, payableBeforePoints.value)) : 0
);
const payTotal = computed(() => round2(cart.goodsTotal + freight.value - pointsOff.value));
const remark = ref('');

/* ---------- 提交 ---------- */
const submitting = ref(false);
const blockReason = ref('');

function submit() {
  if (submitting.value) return;
  blockReason.value = '';
  if (!cart.selectedLines.length) {
    blockReason.value = '没有勾选的商品，请先回购物车选择';
    return;
  }
  if (!address.value) {
    blockReason.value = '请选择一个收货地址';
    return;
  }
  if (invoiceKind.value === 'company') {
    companyTouched.value = true;
    if (Object.keys(companyErrors.value).length) {
      blockReason.value = '开票信息不完整，请补全单位名称与纳税人识别号';
      return;
    }
  }
  if (pointsOn.value && pointsDisabled.value) {
    pointsOn.value = false;
  }
  submitting.value = true;
  window.setTimeout(finish, 900);
}

function finish() {
  const now = new Date();
  const orderNo = `HW${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}${pad(now.getHours())}${pad(now.getMinutes())}`;
  const createdAt = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())} ${pad(now.getHours())}:${pad(now.getMinutes())}`;
  const a = address.value;
  if (!a) {
    submitting.value = false;
    blockReason.value = '请选择一个收货地址';
    return;
  }
  // haiwu-shop 未实现：订单仍为前端快照，字段名对齐 §4.2.6 的响应形状
  const snapshot = {
    orderNo,
    createdAt,
    items: cart.selectedLines.map((l) => ({
      id: l.product.id,
      name: l.product.name,
      image: l.product.image,
      imageAlt: l.product.imageAlt,
      specs: l.specs,
      price: l.product.price,
      qty: l.qty,
    })),
    goodsTotal: cart.goodsTotal,
    discount: 0,
    pointsOff: pointsOff.value,
    freight: freight.value,
    payTotal: payTotal.value,
    address: `${a.receiver} ${maskPhone(a.phone)} · ${a.regionFullName} ${a.detail}`,
    deliverySlot: slot.value,
    invoice: invoiceText.value,
    remark: remark.value.trim(),
  };
  try {
    sessionStorage.setItem('haiwu-last-order', JSON.stringify(snapshot));
  } catch {
    blockReason.value = '浏览器禁用了本地存储，订单快照未能保存';
  }
  cart.removeSelected();
  submitting.value = false;
  router.push({ name: 'order-success', query: { no: orderNo } });
}
</script>

<template>
  <div class="container checkout">
    <nav class="crumbs">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink to="/cart">购物车</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>核对订单</span>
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
        <li class="step is-now" aria-current="step">
          <span class="dot"><em class="n">2</em><i class="tick"></i></span>
          <span class="s-label">核对订单</span>
          <Icon name="caret-right" :size="12" class="s-arrow" />
        </li>
        <li class="step is-next">
          <span class="dot"><em class="n">3</em><i class="tick"></i></span>
          <span class="s-label">支付</span>
          <Icon name="caret-right" :size="12" class="s-arrow" />
        </li>
        <li class="step is-next">
          <span class="dot"><em class="n">4</em><i class="tick"></i></span>
          <span class="s-label">完成</span>
        </li>
      </ol>
      <p class="steps-mini">核对订单（2/4）</p>
    </section>

    <div v-if="!cart.selectedLines.length" class="card empty-card reveal">
      <div class="empty">
        <Icon name="cart-simple" :size="32" />
        <strong>没有待结算的商品</strong>
        <span>购物车里至少勾选一件商品，才能进入核对订单。</span>
        <RouterLink to="/cart" class="btn primary sm">回购物车</RouterLink>
      </div>
    </div>

    <div v-else class="co-body">
      <div class="co-main">
        <section class="card block reveal">
          <header class="b-head">
            <h2><Icon name="map-pin" :size="16" /> 收货地址</h2>
            <RouterLink to="/user/addresses" class="b-link">编辑地址</RouterLink>
          </header>

          <p v-if="addressError" class="f-note err-text" role="alert">
            <Icon name="warning-circle" :size="13" />{{ addressError }}
            <button class="b-link" type="button" @click="loadAddresses">重试</button>
          </p>

          <ul v-if="list.length" class="ad-list" role="radiogroup" aria-label="收货地址">
            <li v-for="a in list" :key="a.id">
              <button
                type="button"
                class="ad"
                :class="{ on: addressId === a.id }"
                role="radio"
                :aria-checked="addressId === a.id"
                @click="addressId = a.id"
              >
                <span class="ad-tick" aria-hidden="true"></span>
                <span class="ad-main">
                  <span class="ad-line">
                    <strong>{{ a.receiver }}</strong>
                    <span class="num">{{ maskPhone(a.phone) }}</span>
                    <span v-if="a.isDefault" class="chip">默认</span>
                    <span v-if="a.addressTag" class="tag tag-jade">{{ a.addressTag }}</span>
                  </span>
                  <span class="ad-addr">{{ a.regionFullName }} {{ a.detail }}</span>
                </span>
              </button>
            </li>
          </ul>

          <p v-else-if="addressLoading" class="f-note">地址加载中…</p>
          <div v-else-if="!addressError" class="ad-empty">
            <p class="f-note">账号下还没有收货地址。</p>
            <RouterLink to="/user/addresses" class="add-ad">
              <Icon name="plus" :size="14" />
              <span>去新增收货地址</span>
            </RouterLink>
          </div>
        </section>

        <section class="card block reveal">
          <header class="b-head">
            <h2><Icon name="package" :size="16" /> 商品清单</h2>
            <button class="b-link toggle" type="button" :aria-expanded="listOpen" @click="listOpen = !listOpen">
              <span>共 <b class="num">{{ cart.selectedCount }}</b> 件</span>
              <Icon :name="listOpen ? 'minus' : 'plus'" :size="13" />
              <span>{{ listOpen ? '收起' : '展开' }}</span>
            </button>
          </header>

          <div v-if="listOpen" class="goods">
            <div v-for="g in buyGroups" :key="g.shopId" class="g-block">
              <p class="g-name">
                <RouterLink :to="`/shop/brand/${g.shopId}`">{{ g.shopName }}</RouterLink>
                <span class="tag tag-jade">{{ g.tag }}</span>
              </p>
              <ul class="g-lines">
                <li v-for="l in g.lines" :key="l.product.id" class="g-line">
                  <RouterLink :to="`/shop/product/${l.product.id}`" class="g-img">
                    <img :src="l.product.image" :alt="l.product.imageAlt" loading="lazy" />
                  </RouterLink>
                  <span class="g-info">
                    <strong>{{ l.product.name }}</strong>
                    <em>{{ l.specs }}</em>
                  </span>
                  <span class="g-qty num">× {{ l.qty }}</span>
                  <span class="price num"><i class="sym">¥</i>{{ yuan(l.product.price) }}</span>
                </li>
              </ul>
            </div>
          </div>
          <p v-else class="note">清单已收起，金额仍按已选 {{ cart.selectedCount }} 件计算。</p>
        </section>

        <section class="card block reveal">
          <header class="b-head">
            <h2><Icon name="truck" :size="16" /> 配送方式</h2>
          </header>
          <div class="pills" role="radiogroup" aria-label="配送方式">
            <button
              type="button"
              class="pill"
              role="radio"
              :aria-checked="delivery === 'express'"
              @click="delivery = 'express'"
            >
              普通快递 <span class="p-free">免运费</span>
            </button>
            <button type="button" class="pill" role="radio" aria-checked="false" disabled>
              次晨达 <span class="p-add num">+¥12</span>
              <span class="p-reason">演示环境未开通</span>
            </button>
            <button type="button" class="pill" role="radio" aria-checked="false" disabled>
              门店自提
              <span class="p-reason">演示环境未开通</span>
            </button>
          </div>
          <p class="f-note">
            普通快递由自营仓发出：{{ freight ? `当前运费 ¥${yuan(freight)}` : `已满 ${cart.freeShippingThreshold} 元，运费全免` }}
          </p>

          <h3 class="sub-title">送达时间</h3>
          <div class="segment" role="radiogroup" aria-label="送达时间段">
            <button
              v-for="s in slots"
              :key="s"
              type="button"
              class="seg"
              role="radio"
              :aria-checked="slot === s"
              @click="slot = s"
            >
              {{ s }}
            </button>
          </div>
        </section>

        <section class="card block reveal">
          <header class="b-head">
            <h2><Icon name="file-text" :size="16" /> 发票</h2>
          </header>
          <div class="pills" role="radiogroup" aria-label="发票类型">
            <button type="button" class="pill" role="radio" :aria-checked="invoiceKind === 'none'" @click="invoiceKind = 'none'">
              不需要
            </button>
            <button
              type="button"
              class="pill"
              role="radio"
              :aria-checked="invoiceKind === 'personal'"
              @click="invoiceKind = 'personal'"
            >
              电子普通发票
            </button>
            <button
              type="button"
              class="pill"
              role="radio"
              :aria-checked="invoiceKind === 'company'"
              @click="invoiceKind = 'company'"
            >
              企业抬头
            </button>
          </div>

          <div v-if="invoiceKind === 'company'" class="inv-form">
            <div class="fld">
              <label for="inv-name">单位名称</label>
              <input id="inv-name" v-model="company.name" :class="{ bad: companyTouched && companyErrors.name }" type="text" placeholder="营业执照上的全称" />
              <p v-if="companyTouched && companyErrors.name" class="field-err">{{ companyErrors.name }}</p>
            </div>
            <div class="fld">
              <label for="inv-tax">纳税人识别号</label>
              <input id="inv-tax" v-model="company.taxNo" :class="{ bad: companyTouched && companyErrors.taxNo }" type="text" placeholder="15 至 20 位数字或字母" />
              <p v-if="companyTouched && companyErrors.taxNo" class="field-err">{{ companyErrors.taxNo }}</p>
            </div>
          </div>
          <p v-else class="f-note">发票随订单开具，{{ invoiceText === '不需要发票' ? '后续可在订单详情补开' : '开票信息：' + invoiceText }}。</p>
        </section>

        <section class="card block reveal">
          <header class="b-head">
            <h2><Icon name="ticket" :size="16" /> 优惠与抵扣</h2>
          </header>

          <!-- v1.5 无券能力（8203）：不渲染选券器，只说明降级 -->
          <p class="f-note">优惠券本期未开通，本单不计优惠。</p>

          <div class="row-switch">
            <div class="rs-text">
              <strong>积分抵扣</strong>
              <em>本单最多可用 {{ pointsNeed }} 积分，抵 ¥{{ yuan(pointsValue) }}</em>
            </div>
            <button
              type="button"
              class="switch"
              role="switch"
              :aria-checked="pointsOn"
              :disabled="pointsDisabled"
              aria-label="使用积分抵扣"
              @click="pointsOn = !pointsOn"
            >
              <i></i>
            </button>
          </div>
          <p v-if="pointsNote" class="f-note">{{ pointsNote }}</p>

          <div class="fld wide remark-fld">
            <label for="co-remark">订单备注</label>
            <textarea
              id="co-remark"
              v-model="remark"
              maxlength="60"
              rows="3"
              placeholder="例如：工作日送达、放到前台即可"
            ></textarea>
            <p class="counter num"><span>{{ remark.length }}</span>/60</p>
          </div>
        </section>
      </div>

      <aside class="co-side">
        <section class="card sum reveal" aria-label="金额明细">
          <h2 class="sum-title">金额明细</h2>
          <dl class="s-rows">
            <div>
              <dt>商品总额</dt>
              <dd class="num">¥{{ yuan(cart.goodsTotal) }}</dd>
            </div>
            <div>
              <dt>积分抵扣</dt>
              <dd class="num off">−¥{{ yuan(pointsOff) }}</dd>
            </div>
            <div>
              <dt>运费（估算）</dt>
              <dd class="num">{{ freight ? `¥${yuan(freight)}` : '免运费' }}</dd>
            </div>
          </dl>
          <p class="s-pay">
            实付
            <b class="price num"><i class="sym">¥</i>{{ yuan(payTotal) }}</b>
          </p>
          <button class="btn primary lg go" type="button" :disabled="submitting" @click="submit">
            {{ submitting ? '提交中' : '提交订单' }}
          </button>
          <p v-if="blockReason" class="s-err" role="alert">
            <Icon name="warning-circle" :size="13" />
            <span>{{ blockReason }}</span>
          </p>
          <p v-if="!address" class="s-err" role="alert">
            <Icon name="warning-circle" :size="13" />
            <span>还没有可用的收货地址，请新增一个</span>
          </p>
          <p class="s-fine">最终运费与应付以服务端订单预览（preview）为准</p>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped lang="scss">
.checkout {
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
  position: relative;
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
.co-body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 322px;
  gap: 16px;
  align-items: start;
}

.co-main {
  display: grid;
  gap: 14px;
}

.co-side {
  position: sticky;
  top: 60px;
}

.block {
  padding: 16px 18px;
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
}

.b-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--ink-3);
  font-size: 12.5px;
  background: none;
  border: 0;
  cursor: pointer;

  &:hover {
    color: var(--brand);
  }
}

.note {
  color: var(--ink-3);
  font-size: 11.5px;
}

/* ---------- 地址 ---------- */
.ad-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.ad {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  width: 100%;
  padding: 12px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface-2);
  text-align: left;
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;

  &:hover {
    border-color: var(--brand-line);
  }

  &.on {
    border-color: var(--brand);
    background: var(--brand-tint);
  }
}

.ad-tick {
  flex: none;
  position: relative;
  width: 16px;
  height: 16px;
  margin-top: 3px;
  border: 1.5px solid var(--line-2);
  border-radius: var(--radius-pill);

  .on & {
    border-color: var(--brand);
    background: var(--brand);

    &::after {
      content: '';
      position: absolute;
      left: 4px;
      top: 1px;
      width: 4px;
      height: 8px;
      border-right: 2px solid var(--on-brand);
      border-bottom: 2px solid var(--on-brand);
      transform: rotate(45deg);
    }
  }
}

.ad-main {
  display: grid;
  gap: 3px;
  min-width: 0;
}

.ad-line {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13.5px;

  .num {
    color: var(--ink-2);
  }
}

.ad-addr {
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.55;
}

.add-ad {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-pill);
  background: none;
  color: var(--ink-2);
  font-size: 12.5px;
  cursor: pointer;

  &:hover {
    border-color: var(--brand);
    color: var(--brand);
    background: var(--brand-tint);
  }
}

.inv-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
}

.ad-empty {
  display: grid;
  gap: 10px;
  justify-items: start;
  padding: 14px;
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
}

.err-text {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--trade);
}

.fld {
  display: grid;
  gap: 5px;

  &.wide {
    grid-column: 1 / -1;
  }

  label {
    color: var(--ink-2);
    font-size: 12.5px;
    font-weight: 600;
  }

  input,
  textarea {
    width: 100%;
    padding: 8px 12px;
    border: 1px solid var(--line-2);
    background: var(--surface);
    font-size: 13px;
  }

  input {
    border-radius: var(--radius-pill);
  }

  textarea {
    border-radius: var(--radius-card);
    resize: none;
  }

  input.bad,
  textarea.bad {
    border-color: var(--brand);
    background: var(--brand-tint);
  }

  input::placeholder,
  textarea::placeholder {
    color: var(--ink-3);
  }

  input:focus-visible,
  textarea:focus-visible {
    border-color: var(--brand);
  }
}

.field-err {
  display: flex;
  align-items: flex-start;
  gap: 5px;
  color: var(--ink-2);
  font-size: 11.5px;
  font-weight: 600;

  &::before {
    content: '';
    flex: none;
    width: 6px;
    height: 6px;
    margin-top: 6px;
    border-radius: var(--radius-pill);
    background: var(--brand);
  }
}

/* ---------- 商品清单 ---------- */
.g-block + .g-block {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}

.g-name {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  font-weight: 600;
  margin-bottom: 8px;

  a:hover {
    color: var(--brand);
  }
}

.g-lines {
  display: grid;
  gap: 8px;
}

.g-line {
  display: grid;
  grid-template-columns: 56px minmax(0, 1fr) 60px 92px;
  align-items: center;
  gap: 10px;

  .price {
    text-align: right;
    font-size: 14px;
  }
}

.g-img {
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

.g-info {
  display: grid;
  gap: 2px;
  min-width: 0;

  strong {
    font-size: 13px;
    font-weight: 600;
    line-height: 1.4;
  }

  em {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.g-qty {
  color: var(--ink-3);
  font-size: 12.5px;
  text-align: right;
}

/* ---------- 选项 pills ---------- */
.pills {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.pill {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 16px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  background: var(--surface);
  color: var(--ink-2);
  font-size: 13px;
  cursor: pointer;
  transition: border-color 0.2s, color 0.2s, background 0.2s;

  &:hover:not(:disabled) {
    border-color: var(--brand);
    color: var(--brand);
  }

  &[aria-checked='true'] {
    border-color: var(--brand);
    background: var(--brand-tint);
    color: var(--brand);
    font-weight: 600;
  }

  &:disabled {
    cursor: not-allowed;
    color: var(--ink-3);
    background: var(--surface-2);
    opacity: 0.7;
  }
}

.p-free {
  color: var(--ink-2);
  font-size: 12px;
}

.p-add {
  color: var(--trade);
  font-size: 12px;
}

.p-reason {
  color: var(--ink-3);
  font-size: 11px;
}

.sub-title {
  margin-top: 4px;
  font-size: 13px;
  font-weight: 700;
  color: var(--ink-2);
}

.segment {
  display: inline-flex;
  padding: 3px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  background: var(--surface-2);
  gap: 2px;
}

.seg {
  padding: 6px 14px;
  border: 0;
  border-radius: var(--radius-pill);
  background: none;
  color: var(--ink-2);
  font-size: 12.5px;
  white-space: nowrap;
  cursor: pointer;

  &:hover {
    color: var(--brand);
  }

  &[aria-checked='true'] {
    background: var(--brand);
    color: var(--on-brand);
    font-weight: 600;
  }
}

.f-note {
  color: var(--ink-3);
  font-size: 11.5px;
}

.row-switch {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--line);

  .rs-text {
    display: grid;
    gap: 2px;

    strong {
      font-size: 13px;
    }

    em {
      font-style: normal;
      color: var(--ink-3);
      font-size: 11.5px;
    }
  }
}

.switch {
  flex: none;
  width: 46px;
  height: 26px;
  padding: 3px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  background: var(--surface-3);
  cursor: pointer;
  transition: background 0.2s, border-color 0.2s;

  i {
    display: block;
    width: 20px;
    height: 20px;
    border-radius: var(--radius-pill);
    background: var(--surface);
    box-shadow: var(--shadow-sm);
    transition: transform 0.2s var(--ease);
  }

  &[aria-checked='true'] {
    background: var(--brand);
    border-color: var(--brand);

    i {
      transform: translateX(20px);
    }
  }

  &:disabled {
    cursor: not-allowed;
    opacity: 0.6;
  }
}

.remark-fld {
  padding-top: 12px;
  border-top: 1px solid var(--line);
}

.counter {
  justify-self: end;
  color: var(--ink-3);
  font-size: 11px;
}

/* ---------- 金额明细 ---------- */
.sum {
  padding: 18px;
  display: grid;
  gap: 12px;
}

.sum-title {
  font-size: 15px;
  font-weight: 700;
}

.s-rows {
  display: grid;
  gap: 8px;
  padding-top: 12px;
  border-top: 1px solid var(--line);

  div {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 10px;
  }

  dt {
    color: var(--ink-3);
    font-size: 12.5px;
  }

  dd {
    margin: 0;
    font-size: 13.5px;

    &.off {
      color: var(--trade);
    }
  }
}

.s-pay {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  color: var(--ink-2);
  font-size: 13px;

  .price {
    font-size: 27px;
  }
}

.go {
  width: 100%;
  justify-content: center;

  &:disabled {
    cursor: progress;
    opacity: 0.7;
  }
}

.s-err {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--brand);
  font-size: 11.5px;
}

.s-fine {
  color: var(--ink-3);
  font-size: 11px;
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

/* ---------- 响应式 ---------- */
@media (max-width: 1080px) {
  .co-body {
    grid-template-columns: 1fr;
  }

  .co-side {
    position: static;
  }
}

@media (max-width: 760px) {
  .ad-list,
  .inv-form {
    grid-template-columns: 1fr;
  }

  .g-line {
    grid-template-columns: 56px minmax(0, 1fr) 84px;

    .g-qty {
      text-align: right;
    }
  }
}

@media (max-width: 640px) {
  .steps {
    display: none;
  }

  .steps-mini {
    display: block;
  }

  .segment {
    display: grid;
    grid-template-columns: 1fr;
    width: 100%;
  }

  .seg {
    text-align: center;
  }

  .toggle .toggle-hide {
    display: none;
  }
}
</style>
