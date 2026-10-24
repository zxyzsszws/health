<script setup lang="ts">
/**
 * 核对订单 → 下单 → 支付（§4.5.1 preview / §4.5.2 create / §4.6 prepay）。
 *
 * 与 mock 时代的根本差异（§8.2）：
 * - **金额只有一个来源**：`orderPreview` 返回的 `goodsAmount / freightAmount / pointDeduct /
 *   payAmount`。前端不再自己算运费、积分抵扣与应付，也不再有 199/8 硬编码。
 * - **下单必须带 `clientToken`（36 位 UUID）与 `expectedPayAmount`**：前者是服务端 Redis SETNX
 *   幂等键，后者与 preview 不一致直接 `2009`。
 * - **配送方式来自 preview 的 `deliveryOptions`**，不是前端写死的三个 pill。
 * - **下单成功后由服务端清购物车**（`source=cart`），前端不再调 `removeSelected`。
 * - 没有任何 `sessionStorage` 快照：`/order/success` 读的是真实订单详情。
 */
import { computed, onMounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { listAddresses } from '@/api/user-api';
import { mockNotify, orderCreate, orderPreview, prepay } from '@/api/shop-api';
import type { OrderCreateRequest, OrderPreviewRequest } from '@/api/shop-api';
import { imageFor } from '@/api/shop-assets';
import { errorMessage } from '@/api/http';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import type { AddressVO } from '@/types/api';
import type { OrderPreviewVO } from '@/types/shop-api';
import { maskPhone, num, yuan } from '@/utils/format';

const cart = useCartStore();
const router = useRouter();
useReveal();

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

/* ---------- 配送 ---------- */
const delivery = ref<'express' | 'morning' | 'pickup'>('express');
/**
 * 配送时段**由服务端下发**（`preview.deliverySlots`），前端不再维护自己的一份白名单。
 * 下单时服务端按同一份 `ShopConfigSupport.DELIVERY_SLOTS` 校验，前端写死三个字符串的结果是：
 * 任一侧调整时段，另一侧就 400，且报错文案只说「取值非法」，联调时极难定位。
 *
 * 首次预览前 `slot` 为空，payload 里就不带 `deliverySlot`（服务端允许省略）；
 * 拿到 `deliverySlots` 后再默认选中第一项。
 */
const slots = computed(() => preview.value?.deliverySlots ?? []);
const slot = ref('');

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
const usePoints = ref(false);
const remark = ref('');

/* ---------- 订单预览（§4.5.1，金额唯一权威） ---------- */
const preview = ref<OrderPreviewVO | null>(null);
const previewLoading = ref(false);
const previewError = ref('');
let previewSeq = 0;

const pointBlock = computed(() => preview.value?.pointDeduct ?? null);
const pointsUsable = computed(() => num(pointBlock.value?.suggestedPoints) > 0);
const usedPoints = computed(() =>
  usePoints.value && pointsUsable.value ? num(pointBlock.value?.suggestedPoints) : 0
);
const pointsNote = computed(() => {
  if (!pointBlock.value) return '';
  if (pointsUsable.value) {
    return `本单可用 ${pointBlock.value.suggestedPoints} 积分，抵 ¥${yuan(pointBlock.value.deductAmount)}`;
  }
  const available = pointBlock.value.availablePoints;
  if (available < pointBlock.value.minPoints) {
    return `积分不足 ${pointBlock.value.minPoints}（当前 ${available}），本单不可抵扣。`;
  }
  return '本单金额不足以使用积分抵扣。';
});

function previewPayload(): OrderPreviewRequest | null {
  if (!addressId.value) return null;
  return {
    source: 'cart',
    addressId: addressId.value,
    deliveryType: delivery.value,
    // 空串不带：首轮预览还不知道服务端的白名单，硬塞一个值会被判「取值非法」
    deliverySlot: slot.value || undefined,
    usedPoints: usedPoints.value,
  };
}

async function loadPreview() {
  const payload = previewPayload();
  if (!payload) {
    preview.value = null;
    previewError.value = '';
    return;
  }
  const mine = ++previewSeq;
  previewLoading.value = true;
  previewError.value = '';
  try {
    const result = await orderPreview(payload);
    if (mine !== previewSeq) return;
    preview.value = result;
    // 服务端首次下发时段列表时默认选中第一项（之后再进来就保留用户的选择）
    if (!slot.value && result.deliverySlots?.length) slot.value = result.deliverySlots[0];
    // 服务端判定本单可用积分不足时，把开关关掉，避免下次预览报 400
    if (usePoints.value && num(result.pointDeduct.suggestedPoints) === 0) usePoints.value = false;
  } catch (e) {
    if (mine !== previewSeq) return;
    preview.value = null;
    previewError.value = errorMessage(e);
  } finally {
    if (mine === previewSeq) previewLoading.value = false;
  }
}

/** 地址 / 配送方式 / 时段 / 积分开关任一变化都要重新预览——金额由服务端重算。 */
let previewTimer = 0;
watch([addressId, delivery, slot, usePoints], () => {
  window.clearTimeout(previewTimer);
  previewTimer = window.setTimeout(() => void loadPreview(), 120);
});

const deliveryOptions = computed(() => preview.value?.deliveryOptions ?? []);
const priceChanged = computed(() => preview.value?.priceChanged ?? []);

/* ---------- 商品清单（仅展示，金额仍以 preview 为准） ---------- */
const listOpen = ref(true);
const buyGroups = computed(() =>
  cart.groups
    .map((g) => ({ ...g, lines: g.lines.filter((l) => l.checked) }))
    .filter((g) => g.lines.length)
);

function lineImage(skuCode: string, imageAlt: string, fileId?: string | null) {
  return imageFor(skuCode, imageAlt, fileId);
}

function shopTag(type: string) {
  return type === 'self' ? '自营' : '入驻';
}

onMounted(async () => {
  await Promise.all([loadAddresses(), cart.ensureLoaded()]);
  await loadPreview();
});

/* ---------- 提交 ---------- */
const submitting = ref(false);
const blockReason = ref('');

function uuid(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  // 兜底：手拼 36 位 v4 形态（后端只校验格式与长度）
  const hex = (n: number) =>
    Array.from({ length: n }, () => Math.floor(Math.random() * 16).toString(16)).join('');
  return `${hex(8)}-${hex(4)}-4${hex(3)}-a${hex(3)}-${hex(12)}`;
}

async function submit() {
  if (submitting.value) return;
  blockReason.value = '';
  if (!cart.selectedCount) {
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
  if (!preview.value) {
    blockReason.value = '订单金额尚未确认，请等预览加载完成';
    return;
  }

  submitting.value = true;
  try {
    const base = previewPayload();
    if (!base) throw new Error('请选择一个收货地址');

    const payload: OrderCreateRequest = {
      ...base,
      clientToken: uuid(),
      expectedPayAmount: preview.value.payAmount,
      remark: remark.value.trim() || undefined,
    };
    if (invoiceKind.value === 'personal') {
      payload.invoiceTitleType = 'personal';
    } else if (invoiceKind.value === 'company') {
      payload.invoiceTitleType = 'company';
      payload.invoiceTitle = company.value.name.trim();
      payload.invoiceTaxNo = company.value.taxNo.trim();
    }

    const created = await orderCreate(payload);

    // 演示环境直接走 mock 渠道：prepay 落 payType，mock-notify 走与真实回调同一条幂等路径。
    // 两步都可能失败（8207 mock 未开启 / 订单已超时），失败也要把用户带到结果页看真实状态。
    let paid = true;
    try {
      await prepay(created.id, 'wechat', 0);
      await mockNotify(created.id);
    } catch {
      paid = false;
    }
    await cart.refresh();
    void router.push({ name: 'order-success', query: { id: created.id, paid: paid ? '1' : '0' } });
  } catch (e) {
    blockReason.value = errorMessage(e);
  } finally {
    submitting.value = false;
  }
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

    <div v-if="!cart.selectedCount && cart.loaded" class="card empty-card reveal">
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
                <span class="tag tag-jade">{{ shopTag(g.shopType) }}</span>
              </p>
              <ul class="g-lines">
                <li v-for="l in g.lines" :key="l.skuId" class="g-line">
                  <RouterLink :to="`/shop/product/${l.productId}`" class="g-img">
                    <img :src="lineImage(l.skuCode, l.imageAlt, l.mainImageFileId)" :alt="l.imageAlt || l.name" loading="lazy" />
                  </RouterLink>
                  <span class="g-info">
                    <strong>{{ l.name }}</strong>
                    <em>{{ l.specText }}</em>
                  </span>
                  <span class="g-qty num">× {{ l.quantity }}</span>
                  <span class="price num"><i class="sym">¥</i>{{ yuan(l.price) }}</span>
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
          <!-- 选项来自 preview 的 `deliveryOptions`（§4.5.1），不是前端写死的 pill -->
          <div class="pills" role="radiogroup" aria-label="配送方式">
            <button
              v-for="opt in deliveryOptions"
              :key="opt.type"
              type="button"
              class="pill"
              role="radio"
              :aria-checked="delivery === opt.type"
              @click="delivery = opt.type"
            >
              {{ opt.label }}
              <span v-if="num(opt.extraFee) > 0" class="p-add num">+¥{{ yuan(opt.extraFee) }}</span>
              <span v-else class="p-free">{{ opt.type === 'pickup' ? '到店自取' : '免运费' }}</span>
              <span class="p-reason">{{ opt.note }}</span>
            </button>
            <span v-if="!deliveryOptions.length" class="f-note">配送选项加载中…</span>
          </div>
          <p class="f-note">
            {{
              num(preview?.freightAmount) > 0
                ? `当前运费 ¥${yuan(preview?.freightAmount)}`
                : `已满 ${cart.freeShippingThreshold} 元，运费全免`
            }}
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
          <p v-else class="f-note">发票信息随订单保存为快照；开票流程尚未开放，{{ invoiceText === '不需要发票' ? '可稍后在订单详情查看' : '当前仅为抬头登记：' + invoiceText }}。</p>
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
              <em v-if="pointsUsable">本单可用 {{ pointBlock?.suggestedPoints }} 积分，抵 ¥{{ yuan(pointBlock?.deductAmount) }}</em>
              <em v-else>{{ pointsNote || '积分信息加载中…' }}</em>
            </div>
            <button
              type="button"
              class="switch"
              role="switch"
              :aria-checked="usePoints"
              :disabled="!pointsUsable"
              aria-label="使用积分抵扣"
              @click="usePoints = !usePoints"
            >
              <i></i>
            </button>
          </div>
          <p v-if="pointsNote && pointsUsable" class="f-note">{{ pointsNote }}</p>
          <p v-if="previewError" class="f-note err-text" role="alert">
            <Icon name="warning-circle" :size="13" />{{ previewError }}
            <button class="b-link" type="button" @click="loadPreview">重试</button>
          </p>
          <p v-if="priceChanged.length" class="f-note err-text" role="alert">
            <Icon name="warning-circle" :size="13" />有 {{ priceChanged.length }} 件商品在加购后调价，金额已按当前价重算。
          </p>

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
          <!-- 全部金额来自 §4.5.1 的 preview，前端只做展示 -->
          <dl class="s-rows">
            <div>
              <dt>商品总额</dt>
              <dd class="num">¥{{ yuan(preview?.goodsAmount ?? cart.goodsTotal) }}</dd>
            </div>
            <div v-if="num(preview?.discountAmount) > 0">
              <dt>优惠</dt>
              <dd class="num off">−¥{{ yuan(preview?.discountAmount) }}</dd>
            </div>
            <div v-if="num(pointBlock?.deductAmount) > 0">
              <dt>积分抵扣</dt>
              <dd class="num off">−¥{{ yuan(pointBlock?.deductAmount) }}</dd>
            </div>
            <div>
              <dt>运费</dt>
              <dd class="num">{{ num(preview?.freightAmount) > 0 ? `¥${yuan(preview?.freightAmount)}` : '免运费' }}</dd>
            </div>
          </dl>
          <p class="s-pay">
            实付
            <b class="price num"><i class="sym">¥</i>{{ yuan(preview?.payAmount ?? cart.payTotal) }}</b>
          </p>
          <button class="btn primary lg go" type="button" :disabled="submitting || !preview" @click="submit">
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
          <p class="s-fine">
            {{ previewLoading ? '正在向服务端确认金额…' : '金额由服务端订单预览（preview）实时计算，下单时按此金额校验' }}
          </p>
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
