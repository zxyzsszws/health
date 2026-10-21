<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { addresses as seedAddresses, coupons } from '@/api/user';
import { useCartStore } from '@/stores/cart';
import { useUserStore } from '@/stores/user';
import { useReveal } from '@/composables/useReveal';
import type { Address } from '@/types/user';
import { maskPhone, yuan } from '@/utils/format';

const cart = useCartStore();
const user = useUserStore();
const router = useRouter();
useReveal();

const POINTS_NEED = 200;
const POINTS_VALUE = 2;

function round2(v: number) {
  return Math.round(v * 100) / 100;
}

function pad(n: number) {
  return String(n).padStart(2, '0');
}

/* ---------- 收货地址 ---------- */
const list = ref<Address[]>(seedAddresses.map((a) => ({ ...a })));
const addressId = ref(list.value.find((a) => a.isDefault)?.id ?? list.value[0]?.id ?? '');
const address = computed(() => list.value.find((a) => a.id === addressId.value) ?? null);

const formOpen = ref(false);
const formTouched = ref(false);
const addressNote = ref('');
const form = ref({ name: '', phone: '', region: '', detail: '' });

const formErrors = computed(() => {
  const e: Record<string, string> = {};
  if (!form.value.name.trim()) e.name = '请填写收货人姓名';
  if (!/^1\d{10}$/.test(form.value.phone.trim())) e.phone = '请填写 11 位手机号，演示环境不校验真实号段';
  if (!form.value.region.trim()) e.region = '请填写省市区，例如 浙江省 杭州市 西湖区';
  if (form.value.detail.trim().length < 5) e.detail = '详细地址至少 5 个字';
  return e;
});

function saveAddress() {
  formTouched.value = true;
  if (Object.keys(formErrors.value).length) return;
  const id = `ad-local-${Date.now()}`;
  list.value.push({
    id,
    name: form.value.name.trim(),
    phone: form.value.phone.trim(),
    region: form.value.region.trim(),
    detail: form.value.detail.trim(),
    tag: '新增',
    isDefault: false,
  });
  addressId.value = id;
  form.value = { name: '', phone: '', region: '', detail: '' };
  formTouched.value = false;
  formOpen.value = false;
  addressNote.value = '新地址仅保存在当前页面，演示数据不落库';
}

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

/* ---------- 优惠与抵扣 ---------- */
const chosenCouponId = computed(() => cart.couponId ?? cart.activeCoupon?.id ?? null);
const couponOptions = computed(() =>
  coupons.map((c) => {
    const ok = c.state === 'unused' && cart.goodsTotal >= c.threshold;
    const reason =
      c.state === 'expired' ? '已过有效期' : c.state === 'used' ? '已使用' : ok ? '' : `未满 ${c.threshold} 元门槛`;
    return { ...c, ok, reason };
  })
);

const payableBeforePoints = computed(() => cart.payTotal);
const pointsEnough = computed(() => user.points >= POINTS_NEED);
const pointsDisabled = computed(() => payableBeforePoints.value <= 0 || !pointsEnough.value);
const pointsNote = computed(() => {
  if (payableBeforePoints.value <= 0) return '当前实付为 0，积分抵扣暂不可用。';
  if (!pointsEnough.value) return `积分不足 ${POINTS_NEED}，当前 ${user.points} 分，无法抵扣。`;
  return '';
});
const pointsOn = ref(false);
const pointsOff = computed(() =>
  pointsOn.value && !pointsDisabled.value ? round2(Math.min(POINTS_VALUE, payableBeforePoints.value)) : 0
);
const freight = computed(() => cart.freight);
const payTotal = computed(() =>
  round2(cart.goodsTotal - cart.discount - pointsOff.value + freight.value)
);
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
    discount: cart.discount,
    pointsOff: pointsOff.value,
    freight: freight.value,
    payTotal: payTotal.value,
    address: `${a.name} ${maskPhone(a.phone)} · ${a.region} ${a.detail}`,
    deliverySlot: slot.value,
    invoice: invoiceText.value,
    remark: remark.value.trim(),
  };
  try {
    sessionStorage.setItem('haiwu-last-order', JSON.stringify(snapshot));
  } catch {
    addressNote.value = '浏览器禁用了本地存储，订单快照未能保存';
  }
  cart.removeSelected();
  cart.couponId = null;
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

          <ul class="ad-list" role="radiogroup" aria-label="收货地址">
            <li v-for="a in list" :key="a.id">
              <button
                type="button"
                class="ad"
                :class="{ on: addressId === a.id }"
                role="radio"
                :aria-checked="addressId === a.id"
                @click="addressId = a.id; addressNote = ''"
              >
                <span class="ad-tick" aria-hidden="true"></span>
                <span class="ad-main">
                  <span class="ad-line">
                    <strong>{{ a.name }}</strong>
                    <span class="num">{{ maskPhone(a.phone) }}</span>
                    <span v-if="a.isDefault" class="chip">默认</span>
                    <span class="tag tag-jade">{{ a.tag }}</span>
                  </span>
                  <span class="ad-addr">{{ a.region }} {{ a.detail }}</span>
                </span>
              </button>
            </li>
          </ul>

          <button class="add-ad" type="button" @click="formOpen = !formOpen" :aria-expanded="formOpen">
            <Icon :name="formOpen ? 'x' : 'plus'" :size="14" />
            <span>{{ formOpen ? '收起' : '添加新地址' }}</span>
          </button>
          <p v-if="addressNote" class="note" role="status">{{ addressNote }}</p>

          <div v-if="formOpen" class="ad-form">
            <div class="fld">
              <label for="ad-name">收货人</label>
              <input id="ad-name" v-model="form.name" :class="{ bad: formTouched && formErrors.name }" type="text" placeholder="请输入真实姓名" />
              <p v-if="formTouched && formErrors.name" class="field-err">{{ formErrors.name }}</p>
            </div>
            <div class="fld">
              <label for="ad-phone">手机号</label>
              <input id="ad-phone" v-model="form.phone" :class="{ bad: formTouched && formErrors.phone }" type="tel" inputmode="numeric" placeholder="11 位手机号" />
              <p v-if="formTouched && formErrors.phone" class="field-err">{{ formErrors.phone }}</p>
            </div>
            <div class="fld">
              <label for="ad-region">所在地区</label>
              <input id="ad-region" v-model="form.region" :class="{ bad: formTouched && formErrors.region }" type="text" placeholder="省 市 区" />
              <p v-if="formTouched && formErrors.region" class="field-err">{{ formErrors.region }}</p>
            </div>
            <div class="fld wide">
              <label for="ad-detail">详细地址</label>
              <input id="ad-detail" v-model="form.detail" :class="{ bad: formTouched && formErrors.detail }" type="text" placeholder="街道、楼栋与门牌号" />
              <p v-if="formTouched && formErrors.detail" class="field-err">{{ formErrors.detail }}</p>
            </div>
            <div class="form-act">
              <button class="btn primary sm" type="button" @click="saveAddress">保存</button>
              <button class="btn ghost sm" type="button" @click="formOpen = false; formTouched = false">取消</button>
              <span class="form-tip">演示数据不落库，刷新页面后恢复示例地址</span>
            </div>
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
            普通快递由自营仓发出：{{ freight ? `当前运费 ¥${yuan(freight)}` : '已满 199 元，运费全免' }}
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

          <ul class="cp-list" role="radiogroup" aria-label="优惠券">
            <li v-for="c in couponOptions" :key="c.id">
              <button
                type="button"
                class="cp"
                :class="{ on: chosenCouponId === c.id }"
                role="radio"
                :aria-checked="chosenCouponId === c.id"
                :disabled="!c.ok"
                @click="cart.couponId = c.id"
              >
                <span class="cv price num"><i class="sym">¥</i>{{ c.value }}</span>
                <span class="ctxt">
                  <strong>{{ c.title }}</strong>
                  <em>{{ c.line }} · {{ c.scope }}，{{ c.expires }} 到期</em>
                </span>
                <span v-if="!c.ok" class="cp-reason">{{ c.reason }}</span>
                <span v-else class="ctick" aria-hidden="true"></span>
              </button>
            </li>
          </ul>

          <div class="row-switch">
            <div class="rs-text">
              <strong>积分抵扣</strong>
              <em>本单最多可用 {{ POINTS_NEED }} 积分，抵 ¥{{ yuan(POINTS_VALUE) }}</em>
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
              <dt>优惠券</dt>
              <dd class="num off">−¥{{ yuan(cart.discount) }}</dd>
            </div>
            <div>
              <dt>积分抵扣</dt>
              <dd class="num off">−¥{{ yuan(pointsOff) }}</dd>
            </div>
            <div>
              <dt>运费</dt>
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
          <p class="s-fine">健康数据仅本机可读，演示环境不产生真实订单</p>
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

.ad-form,
.inv-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface-2);
}

.inv-form {
  background: var(--surface);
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

.form-act {
  grid-column: 1 / -1;
  display: flex;
  align-items: center;
  gap: 8px;
}

.form-tip {
  color: var(--ink-3);
  font-size: 11.5px;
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

/* ---------- 优惠券 ---------- */
.cp-list {
  display: grid;
  gap: 8px;
}

.cp {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 9px 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  background: var(--surface-2);
  text-align: left;
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;

  .cv {
    font-size: 19px;
    flex: none;
  }

  .ctxt {
    display: grid;
    min-width: 0;

    strong {
      font-size: 13px;
      font-weight: 600;
    }

    em {
      font-style: normal;
      color: var(--ink-3);
      font-size: 11px;
    }
  }

  &:hover:not(:disabled) {
    border-color: var(--brand-line);
  }

  &.on {
    border-color: var(--brand);
    background: var(--brand-tint);
  }

  &:disabled {
    cursor: not-allowed;
    opacity: 0.62;
  }
}

.cp-reason {
  margin-left: auto;
  flex: none;
  color: var(--ink-3);
  font-size: 11.5px;
}

.ctick {
  flex: none;
  margin-left: auto;
  position: relative;
  width: 16px;
  height: 16px;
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
  .ad-form,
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
