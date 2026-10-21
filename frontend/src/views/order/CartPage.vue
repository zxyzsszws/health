<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { allListings } from '@/api/shop';
import { coupons, favProductIds } from '@/api/user';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import type { CartLine } from '@/types/shop';
import { yuan } from '@/utils/format';

const cart = useCartStore();
const router = useRouter();
useReveal();

const FREE_TARGET = 199;
const LOW_STOCK = 50;

const pending = ref<'' | 'bulk' | 'clear'>('');
const couponHint = ref('');

const allSelected = computed(() => cart.lines.every((l) => l.selected));
const chosenCouponId = computed(() => cart.couponId ?? cart.activeCoupon?.id ?? null);
const cartIds = computed(() => cart.lines.map((l) => l.product.id));
const recommends = computed(() =>
  allListings.filter((p) => !cartIds.value.includes(p.id)).slice(0, 4)
);

const nearestCoupon = computed(() => {
  const usable = coupons.filter((c) => c.state === 'unused' && c.threshold > cart.goodsTotal);
  return usable.sort((a, b) => a.threshold - b.threshold)[0] ?? null;
});

const gapToFree = computed(() => Math.max(0, FREE_TARGET - cart.goodsTotal));
const freePercent = computed(() => Math.min(100, Math.round((cart.goodsTotal / FREE_TARGET) * 100)));
const noCouponReason = computed(() =>
  nearestCoupon.value
    ? `，再选 ¥${yuan(nearestCoupon.value.threshold - cart.goodsTotal)} 可用「满 ${nearestCoupon.value.threshold} 减 ${nearestCoupon.value.value}」`
    : '，示例券的门槛都还没达到'
);

function groupTotal(lines: CartLine[]): number {
  const sum = lines
    .filter((l) => l.selected)
    .reduce((s, l) => s + l.qty * l.product.price, 0);
  return Math.round(sum * 100) / 100;
}

function groupSelected(lines: CartLine[]): boolean {
  return lines.every((l) => l.selected);
}

function pickCoupon(id: string) {
  cart.couponId = id;
  couponHint.value = '';
}

watch(
  () => cart.applicableCoupons.map((c) => c.id).join('|'),
  (ids) => {
    if (!cart.couponId) return;
    if (ids.split('|').includes(cart.couponId)) return;
    cart.couponId = null;
    couponHint.value = '满减门槛变化，已自动取消优惠券';
  }
);

function confirmPending() {
  if (pending.value === 'bulk') cart.removeSelected();
  if (pending.value === 'clear') cart.clear();
  pending.value = '';
  couponHint.value = '';
}

function moveToFavorite(line: CartLine) {
  cart.remove(line.product.id);
  if (!favProductIds.includes(line.product.id)) favProductIds.unshift(line.product.id);
  cart.toast = `${line.product.name} 已移入我的收藏`;
  window.setTimeout(() => (cart.toast = ''), 2200);
}

function goCheckout() {
  router.push({ name: 'checkout' });
}
</script>

<template>
  <div class="container cart-page">
    <nav class="crumbs">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>购物车</span>
    </nav>

    <div v-if="!cart.lines.length" class="card empty-card reveal">
      <div class="empty">
        <Icon name="cart-simple" :size="34" />
        <strong>购物车还是空的</strong>
        <span>先把日常喝的茶饮和家里要用的监测设备收进来，结算时会自动按店铺分组。</span>
        <div class="empty-act">
          <RouterLink to="/shop" class="btn primary sm">去逛商城</RouterLink>
          <RouterLink to="/ai/tongue" class="btn ghost sm">按体质选品</RouterLink>
        </div>
      </div>
    </div>

    <template v-else>
      <div class="cart-body">
        <section class="cart-main reveal" aria-label="购物车商品">
          <div class="card cart-card">
            <div class="head-row">
              <button
                type="button"
                class="check"
                :class="{ on: allSelected, some: !allSelected && cart.selectedCount > 0 }"
                role="checkbox"
                :aria-checked="allSelected"
                aria-label="全选购物车商品"
                @click="cart.toggleAll()"
              ></button>
              <span class="h-all">全选</span>
              <span class="h-name">商品 / 规格</span>
              <span class="h-price">单价</span>
              <span class="h-qty">数量</span>
              <span class="h-sub">小计</span>
              <span class="h-act">操作</span>
            </div>

            <div v-for="g in cart.groups" :key="g.shopId" class="group">
              <header class="g-head">
                <button
                  type="button"
                  class="check"
                  :class="{ on: groupSelected(g.lines) }"
                  role="checkbox"
                  :aria-checked="groupSelected(g.lines)"
                  :aria-label="`选择 ${g.shopName} 的全部商品`"
                  @click="cart.toggleShop(g.shopId)"
                ></button>
                <RouterLink class="g-shop" :to="`/shop/brand/${g.shopId}`">{{ g.shopName }}</RouterLink>
                <span class="tag tag-jade">{{ g.tag }}</span>
                <span class="g-count num">{{ g.lines.length }} 种</span>
                <p class="g-total">
                  合计
                  <b class="price num"><i class="sym">¥</i>{{ yuan(groupTotal(g.lines)) }}</b>
                </p>
              </header>

              <ul class="lines">
                <li
                  v-for="l in g.lines"
                  :key="l.product.id"
                  class="line"
                  :class="{ off: !l.selected }"
                >
                  <button
                    type="button"
                    class="check"
                    :class="{ on: l.selected }"
                    role="checkbox"
                    :aria-checked="l.selected"
                    :aria-label="`选择 ${l.product.name}`"
                    @click="cart.toggle(l.product.id)"
                  ></button>

                  <RouterLink class="media" :to="`/shop/product/${l.product.id}`">
                    <img :src="l.product.image" :alt="l.product.imageAlt" loading="lazy" />
                  </RouterLink>

                  <div class="info">
                    <h3 class="lname">
                      <RouterLink :to="`/shop/product/${l.product.id}`">{{ l.product.name }}</RouterLink>
                    </h3>
                    <p class="lspecs">{{ l.specs }}</p>
                    <p class="lmeta">{{ l.product.brand }} · {{ l.product.category }}</p>
                  </div>

                  <p class="cell price-cell">
                    <span class="lbl">单价</span>
                    <span class="price num"><i class="sym">¥</i>{{ yuan(l.product.price) }}</span>
                  </p>

                  <div class="cell qty-cell">
                    <span class="lbl">数量</span>
                    <div class="stepper">
                      <button
                        type="button"
                        class="stp"
                        :disabled="l.qty <= 1"
                        :aria-label="`减少 ${l.product.name} 的数量`"
                        @click="cart.setQty(l.product.id, l.qty - 1)"
                      >
                        <Icon name="minus" :size="13" />
                      </button>
                      <span class="qty num">{{ l.qty }}</span>
                      <button
                        type="button"
                        class="stp"
                        :disabled="l.qty >= l.product.stock"
                        :aria-label="`增加 ${l.product.name} 的数量`"
                        @click="cart.setQty(l.product.id, l.qty + 1)"
                      >
                        <Icon name="plus" :size="13" />
                      </button>
                    </div>
                    <p v-if="l.product.stock <= LOW_STOCK" class="stock warn">仅剩 {{ l.product.stock }} 件</p>
                    <p v-else class="stock">库存充足</p>
                    <p v-if="l.qty >= l.product.stock" class="stock cap">已达库存上限</p>
                  </div>

                  <p class="cell sub-cell">
                    <span class="lbl">小计</span>
                    <span class="price num sub"><i class="sym">¥</i>{{ yuan(l.qty * l.product.price) }}</span>
                  </p>

                  <div class="cell act-cell">
                    <span class="lbl">操作</span>
                    <div class="acts">
                      <button
                        type="button"
                        class="icon-btn"
                        :aria-label="`把 ${l.product.name} 移入收藏`"
                        @click="moveToFavorite(l)"
                      >
                        <Icon name="star" :size="16" />
                      </button>
                      <button
                        type="button"
                        class="icon-btn"
                        :aria-label="`删除 ${l.product.name}`"
                        @click="cart.remove(l.product.id)"
                      >
                        <Icon name="trash" :size="16" />
                      </button>
                    </div>
                  </div>
                </li>
              </ul>
            </div>

            <div v-if="cart.selectedCount" class="bulk">
              <p class="b-info">已选 <b class="num">{{ cart.selectedCount }}</b> 件</p>
              <div v-if="!pending" class="b-acts">
                <button class="btn ghost sm" type="button" @click="pending = 'bulk'">批量删除</button>
                <button class="btn ghost sm" type="button" @click="pending = 'clear'">清空购物车</button>
              </div>
              <div v-else class="b-confirm" role="alert">
                <Icon name="warning-circle" :size="15" />
                <span>
                  {{
                    pending === 'bulk'
                      ? `确认删除选中的 ${cart.selectedCount} 件商品？`
                      : '确认清空购物车里的全部商品？'
                  }}
                </span>
                <button class="btn primary sm" type="button" @click="confirmPending">确认</button>
                <button class="btn ghost sm" type="button" @click="pending = ''">取消</button>
              </div>
            </div>
          </div>
        </section>

        <aside class="cart-side">
          <section class="card coupon-card reveal" aria-label="优惠券">
            <h3 class="cb-title">优惠券</h3>
            <p class="cb-note">按已选商品金额 {{ yuan(cart.goodsTotal) }} 元判断门槛</p>

            <ul v-if="cart.applicableCoupons.length" class="coupon-list" role="radiogroup" aria-label="可用优惠券">
              <li v-for="c in cart.applicableCoupons" :key="c.id">
                <button
                  type="button"
                  class="coupon"
                  :class="{ on: chosenCouponId === c.id }"
                  role="radio"
                  :aria-checked="chosenCouponId === c.id"
                  @click="pickCoupon(c.id)"
                >
                  <span class="cv price num"><i class="sym">¥</i>{{ c.value }}</span>
                  <span class="ctxt">
                    <strong>{{ c.title }}</strong>
                    <em>满 {{ c.threshold }} 可用 · {{ c.scope }}，{{ c.expires }} 到期</em>
                  </span>
                  <span class="ctick" aria-hidden="true"></span>
                </button>
              </li>
            </ul>
            <p v-else class="cb-none">
              无可用优惠券<span>{{ noCouponReason }}</span>
            </p>

            <p v-if="couponHint" class="cb-hint" role="status">
              <Icon name="warning-circle" :size="13" />
              <span>{{ couponHint }}</span>
            </p>
          </section>

          <section class="card sum" aria-label="结算金额">
            <p class="s-count">已选 <b class="num">{{ cart.selectedCount }}</b> 件</p>

            <div v-if="cart.goodsTotal < FREE_TARGET" class="free-bar">
              <div class="fb-track" role="presentation">
                <i :style="{ width: `${freePercent}%` }"></i>
              </div>
              <p>
                满 {{ FREE_TARGET }} 免运费，还差
                <b class="price num">¥{{ yuan(gapToFree) }}</b>
              </p>
            </div>
            <p v-else class="free-done">
              <Icon name="truck" :size="14" />
              <span>已达包邮门槛，运费全免</span>
            </p>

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
                <dt>运费</dt>
                <dd class="num">{{ cart.freight ? `¥${yuan(cart.freight)}` : '免运费' }}</dd>
              </div>
            </dl>

            <p class="s-pay">
              实付
              <b class="price num"><i class="sym">¥</i>{{ yuan(cart.payTotal) }}</b>
            </p>
            <button
              class="btn primary lg go"
              type="button"
              :disabled="!cart.selectedCount"
              @click="goCheckout"
            >
              去结算
            </button>
            <p v-if="!cart.selectedCount" class="s-blocked">请先勾选要结算的商品</p>
            <p class="s-fine">健康数据仅本机可读，演示环境不产生真实订单</p>
          </section>
        </aside>
      </div>

      <section class="guess reveal">
        <header class="sec-head">
          <div>
            <h2>猜你喜欢</h2>
            <p>按购物车里的类目与常购品牌补充</p>
          </div>
          <RouterLink to="/shop/list" class="more">
            全部商品 <Icon name="arrow-right" :size="13" />
          </RouterLink>
        </header>
        <div v-if="recommends.length" class="grid">
          <ProductCard v-for="p in recommends" :key="p.id" :product="p" />
        </div>
        <p v-else class="no-rec">示例商品已全部在购物车里，暂时没有可推荐的新品。</p>
      </section>

      <div class="m-bar" aria-label="结算摘要">
        <p class="mb-pay">
          实付
          <b class="price num"><i class="sym">¥</i>{{ yuan(cart.payTotal) }}</b>
        </p>
        <p class="mb-count">已选 {{ cart.selectedCount }} 件</p>
        <button
          class="btn primary go"
          type="button"
          :disabled="!cart.selectedCount"
          @click="goCheckout"
        >
          去结算
        </button>
      </div>
      <div class="bar-pad" aria-hidden="true"></div>
    </template>
  </div>
</template>

<style scoped lang="scss">
.cart-page {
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

.empty-card {
  padding: 12px;

  .empty span {
    max-width: 42ch;
  }

  :deep(svg) {
    color: var(--brand);
  }
}

.empty-act {
  display: flex;
  gap: 10px;
}

/* ---------- 列布局 ---------- */
.head-row,
.line {
  display: grid;
  grid-template-columns: 56px 88px minmax(0, 1fr) 104px 148px 110px 78px;
  align-items: center;
  gap: 10px;
}

.head-row {
  padding: 11px 16px;
  border-bottom: 1px solid var(--line);
  background: var(--surface-2);
  color: var(--ink-3);
  font-size: 12px;

  .h-price,
  .h-qty,
  .h-sub {
    text-align: right;
  }

  .h-act {
    text-align: center;
  }

  .h-all {
    color: var(--ink-2);
  }
}

.cart-card {
  overflow: hidden;
}

.group + .group {
  border-top: 1px solid var(--line-2);
}

.g-head {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 12px 16px;
  background: var(--surface);

  .g-shop {
    font-weight: 600;
    font-size: 13.5px;

    &:hover {
      color: var(--brand);
    }
  }

  .g-count {
    color: var(--ink-3);
    font-size: 12px;
  }

  .g-total {
    margin-left: auto;
    display: flex;
    align-items: baseline;
    gap: 6px;
    color: var(--ink-3);
    font-size: 12.5px;

    .price {
      font-size: 16px;
    }
  }
}

.lines {
  border-top: 1px solid var(--line);
}

.line {
  padding: 14px 16px;
  transition: opacity 0.2s, background 0.2s;

  & + .line {
    border-top: 1px dashed var(--line);
  }

  &:hover {
    background: var(--surface-2);
  }

  &.off {
    opacity: 0.62;
  }
}

.check {
  flex: none;
  display: inline-grid;
  place-items: center;
  width: 20px;
  height: 20px;
  padding: 0;
  border: 1.5px solid var(--line-2);
  border-radius: var(--radius-pill);
  background: var(--surface);
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;

  &::after {
    content: '';
    width: 10px;
    height: 0;
    border-bottom: 2px solid transparent;
    transform: rotate(-45deg) translateY(-1px);
    transition: border-color 0.16s;
  }

  &:hover {
    border-color: var(--brand);
  }

  &.on {
    background: var(--brand);
    border-color: var(--brand);

    &::after {
      height: 5px;
      border-right: 2px solid var(--on-brand);
      border-bottom: 2px solid var(--on-brand);
      transform: rotate(45deg) translate(-1px, -2px);
    }
  }

  &.some::after {
    height: 0;
    border-bottom-color: var(--brand);
    transform: none;
  }
}

.media {
  display: block;
  width: 80px;
  height: 80px;
  border-radius: var(--radius-card);
  background: var(--surface-3);
  overflow: hidden;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.info {
  min-width: 0;

  .lname {
    font-size: 14px;
    font-weight: 600;
    line-height: 1.45;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;

    a:hover {
      color: var(--brand);
    }
  }

  .lspecs {
    margin-top: 3px;
    color: var(--ink-3);
    font-size: 12px;
  }

  .lmeta {
    margin-top: 2px;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.price-cell,
.sub-cell {
  text-align: right;

  .price {
    font-size: 15px;
  }

  .sub {
    font-size: 17px;
  }
}

.qty-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 3px;
}

.stepper {
  display: inline-flex;
  align-items: center;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  background: var(--surface);
  overflow: hidden;

  .qty {
    min-width: 34px;
    text-align: center;
    font-size: 13.5px;
    font-weight: 600;
  }
}

.stp {
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border: 0;
  background: none;
  color: var(--ink-2);
  cursor: pointer;

  &:hover:not(:disabled) {
    color: var(--brand);
    background: var(--brand-tint);
  }

  &:disabled {
    color: var(--ink-3);
    cursor: not-allowed;
    opacity: 0.55;
  }
}

.stock {
  color: var(--ink-3);
  font-size: 11px;

  &.warn,
  &.cap {
    color: var(--ink-2);
    font-weight: 600;
  }
}

.act-cell {
  display: flex;
  justify-content: center;
}

.acts {
  display: flex;
  gap: 6px;

  .icon-btn {
    width: 30px;
    height: 30px;
  }
}

.lbl {
  display: none;
}

/* ---------- 批量操作 ---------- */
.bulk {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  border-top: 1px solid var(--line-2);
  background: var(--surface-2);

  .b-info {
    color: var(--ink-3);
    font-size: 12.5px;

    b {
      color: var(--ink);
    }
  }

  .b-acts {
    margin-left: auto;
    display: flex;
    gap: 8px;
  }

  .b-confirm {
    margin-left: auto;
    display: flex;
    align-items: center;
    gap: 8px;
    color: var(--ink-2);
    font-size: 12.5px;

    :deep(svg) {
      color: var(--brand);
    }
  }
}

/* ---------- 侧栏 ---------- */
.cart-body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 328px;
  gap: 16px;
  align-items: start;
}

.cart-side {
  display: grid;
  gap: 14px;
  position: sticky;
  top: 60px;
}

.coupon-card {
  padding: 16px;

  .cb-title {
    font-size: 14px;
    font-weight: 700;
  }

  .cb-note {
    margin-top: 3px;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.coupon-list {
  display: grid;
  gap: 8px;
  margin-top: 12px;
}

.coupon {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 8px 16px;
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
      line-height: 1.5;
    }
  }

  .ctick {
    flex: none;
    width: 16px;
    height: 16px;
    border: 1.5px solid var(--line-2);
    border-radius: var(--radius-pill);
    position: relative;
  }

  &:hover {
    border-color: var(--brand-line);
  }

  &.on {
    border-color: var(--brand);
    background: var(--brand-tint);

    .ctick {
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
}

.cb-none {
  margin-top: 12px;
  padding: 10px 14px;
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  color: var(--ink-3);
  font-size: 12px;
}

.cb-hint {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 10px;
  color: var(--brand);
  font-size: 11.5px;
}

.sum {
  padding: 16px;
  display: grid;
  gap: 12px;

  .s-count {
    color: var(--ink-3);
    font-size: 13px;

    b {
      color: var(--ink);
      font-weight: 700;
    }
  }
}

.free-bar {
  display: grid;
  gap: 5px;

  .fb-track {
    height: 6px;
    border-radius: var(--radius-pill);
    background: var(--surface-3);
    overflow: hidden;

    i {
      display: block;
      height: 100%;
      border-radius: var(--radius-pill);
      background: var(--brand);
      transition: width 0.25s var(--ease);
    }
  }

  p {
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.free-done {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--brand);
  font-size: 11.5px;
}

.s-rows {
  display: grid;
  gap: 7px;
  padding-top: 4px;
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
  padding-top: 10px;
  border-top: 1px solid var(--line);
  color: var(--ink-2);
  font-size: 13px;

  .price {
    font-size: 26px;
  }
}

.go {
  width: 100%;
  justify-content: center;

  &:disabled {
    cursor: not-allowed;
    opacity: 0.55;
  }
}

.s-blocked {
  color: var(--brand);
  font-size: 11.5px;
  text-align: center;
}

.s-fine {
  color: var(--ink-3);
  font-size: 11px;
  line-height: 1.6;
}

/* ---------- 猜你喜欢 ---------- */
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

.no-rec {
  padding: 18px;
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  color: var(--ink-3);
  font-size: 12.5px;
}

.m-bar {
  display: none;
}

.bar-pad {
  display: none;
}

/* ---------- 响应式 ---------- */
@media (max-width: 1180px) {
  .head-row,
  .line {
    grid-template-columns: 52px 80px minmax(0, 1fr) 92px 132px 100px 70px;
  }

  .media {
    width: 72px;
    height: 72px;
  }
}

@media (max-width: 1080px) {
  .cart-body {
    grid-template-columns: 1fr;
  }

  .cart-side {
    position: static;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 860px) {
  .grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 760px) {
  .cart-side {
    grid-template-columns: 1fr;
  }

  .sum {
    display: none;
  }

  .head-row {
    display: none;
  }

  .line {
    grid-template-columns: 26px 76px minmax(0, 1fr);
    grid-template-areas:
      'sel media info'
      'price price price'
      'qty qty qty'
      'sub sub sub'
      'act act act';
    row-gap: 8px;
  }

  .line .check {
    grid-area: sel;
  }

  .media {
    grid-area: media;
  }

  .info {
    grid-area: info;
  }

  .price-cell {
    grid-area: price;
  }

  .qty-cell {
    grid-area: qty;
  }

  .sub-cell {
    grid-area: sub;
  }

  .act-cell {
    grid-area: act;
    justify-content: flex-start;
  }

  .price-cell,
  .sub-cell,
  .qty-cell {
    display: flex;
    align-items: baseline;
    justify-content: flex-end;
    gap: 10px;
    text-align: right;
  }

  .qty-cell {
    flex-direction: row;
    align-items: center;
  }

  .lbl {
    display: inline;
    color: var(--ink-3);
    font-size: 11.5px;
    margin-right: auto;
  }

  .stock {
    display: none;
  }

  .bulk {
    flex-wrap: wrap;
  }

  .m-bar {
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 45;
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 10px 16px;
    border-top: 1px solid var(--line);
    background: var(--surface);
    box-shadow: var(--shadow-md);

    .mb-pay {
      display: flex;
      align-items: baseline;
      gap: 5px;
      color: var(--ink-3);
      font-size: 12px;

      .price {
        font-size: 20px;
      }
    }

    .mb-count {
      color: var(--ink-3);
      font-size: 11.5px;
    }

    .go {
      margin-left: auto;
      min-width: 118px;
    }
  }

  .bar-pad {
    display: block;
    height: 72px;
  }
}

@media (max-width: 460px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
