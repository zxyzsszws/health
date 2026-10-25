<script setup lang="ts">
import { errorMessage } from '@/api/http';
/**
 * 购物车（§4.4 `GET/POST/PUT/DELETE /shop/cart-item`）。
 *
 * 与 mock 时代的差异（§8.2）：
 * - 行是 `CartLineVO`：`checked`（不是 `selected`）、`quantity`（不是 `qty`）、
 *   `specText`（不是 `specs`）、`skuId` 才是增删改的键（不是商品 id）。
 * - **金额只认 `summary`**：商品总额 / 运费 / 实付 / 包邮差额全部由服务端算好，
 *   前端不再乘加，也不再有 199/8 的硬编码。
 * - 写接口全部返回 `data: null`，所以每个动作都由 store 内部串行执行后重拉整车。
 * - 「移入收藏」走 community 的 product 收藏（v1.5 已落地），写入成功后**不删行**。
 */
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { recommend } from '@/api/shop-api';
import { imageFor } from '@/api/shop-assets';
import { useCartStore } from '@/stores/cart';
import { useUserStore } from '@/stores/user';
import { useReveal } from '@/composables/useReveal';
import { confirmAction } from '@/composables/useConfirm';
import { num, yuan } from '@/utils/format';
import type { CartLineVO, ProductCardVO } from '@/types/shop-api';

const cart = useCartStore();
const user = useUserStore();
const router = useRouter();
useReveal();

const allSelected = computed(() => cart.allSelected);
const lowStock = computed(() => cart.lowStockThreshold);

/** 包邮门槛与差额由 `summary` 下发（`thresholdGap` 已按已选金额算好）。 */
const freeTarget = computed(() => cart.freeShippingThreshold);
const gapToFree = computed(() => cart.thresholdGap);
const freePercent = computed(() =>
  freeTarget.value
    ? Math.min(100, Math.round(((freeTarget.value - gapToFree.value) / freeTarget.value) * 100))
    : 0
);

/* ---------- 猜你喜欢：后端推荐位，剔掉已在车里的商品 ---------- */
const recos = ref<ProductCardVO[]>([]);

async function loadRecos() {
  try {
    const list = await recommend(12);
    const inCart = new Set(cart.lines.map((l) => l.productId));
    recos.value = list.filter((p) => !inCart.has(p.id)).slice(0, 4);
  } catch {
    recos.value = [];
  }
}

onMounted(async () => {
  await cart.ensureLoaded();
  void loadRecos();
});

/** 单行小计：行单价（服务端权威）乘数量，仅用于展示。 */
function lineSubtotal(line: CartLineVO): number {
  return num(line.price) * line.quantity;
}

/** 店铺已选合计：同上，逐行累加；**不是**运费/应付的估算。 */
function groupSelectedTotal(lines: CartLineVO[]): number {
  return lines.filter((l) => l.checked).reduce((s, l) => s + lineSubtotal(l), 0);
}

function groupSelected(lines: CartLineVO[]): boolean {
  return lines.length > 0 && lines.every((l) => l.checked);
}

/** 批量/清空确认的忙碌标记，防止确认框连点重复提交。 */
const busy = ref(false);

function confirmPending() {
  void (async () => {
    const ok = await confirmAction({
      title: '清空购物车？',
      body: `将移除全部 ${cart.lines.length} 件商品。`,
      detail: '清空后不可恢复，已选中的商品也会一并移除。',
      confirmText: '清空',
      danger: true,
    });
    if (!ok) return;
    busy.value = true;
    try {
      await cart.clear();
    } finally {
      busy.value = false;
    }
  })();
}

function confirmBulk() {
  void (async () => {
    const selected = cart.selectedCount;
    if (!selected) return;
    const ok = await confirmAction({
      title: `删除选中的 ${selected} 件商品？`,
      body: '仅移除已勾选的条目，未勾选的商品保留。',
      confirmText: '删除',
      danger: true,
    });
    if (!ok) return;
    busy.value = true;
    try {
      await cart.removeSelected();
    } finally {
      busy.value = false;
    }
  })();
}

async function removeLine(line: CartLineVO) {
  const ok = await confirmAction({
    title: '从购物车移除这件商品？',
    body: `${line.name} ${line.specText}，数量 ${line.quantity}。`,
    confirmText: '移除',
    danger: true,
  });
  if (!ok) return;
  await cart.remove(line.skuId);
}

function shopTag(type: string) {
  return type === 'self' ? '自营' : '入驻';
}

function lineImage(line: CartLineVO) {
  return imageFor(line.skuCode, line.imageAlt, line.mainImageFileId);
}

async function moveToFavorite(line: CartLineVO) {
  if (!user.loggedIn) {
    void router.push({ name: 'login', query: { redirect: '/cart' } });
    return;
  }
  try {
    const { setFavorite } = await import('@/api/community');
    await setFavorite('product', line.productId, true);
    cart.notify(`${line.name} 已收藏，购物车条目保留`);
  } catch (e) { cart.notify(errorMessage(e)); }
}

function goCheckout() {
  if (!user.loggedIn) {
    void router.push({ name: 'login', query: { redirect: '/checkout' } });
    return;
  }
  void router.push({ name: 'checkout' });
}

function goLogin() {
  void router.push({ name: 'login', query: { redirect: '/cart' } });
}
</script>

<template>
  <div class="container cart-page">
    <nav class="crumbs">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>购物车</span>
    </nav>

    <div v-if="!user.loggedIn" class="card empty-card reveal">
      <div class="empty">
        <Icon name="user-circle" :size="34" />
        <strong>登录后查看购物车</strong>
        <span>购物车接口需要登录态（§4.4）。登录后加购的商品会存在服务端，换设备也能看到。</span>
        <div class="empty-act">
          <button class="btn primary sm" type="button" @click="goLogin">去登录</button>
          <RouterLink to="/shop" class="btn ghost sm">先去逛逛</RouterLink>
        </div>
      </div>
    </div>

    <div v-else-if="!cart.loaded && cart.loading" class="card empty-card reveal" aria-busy="true">
      <div class="empty">
        <Icon name="arrows-clockwise" :size="28" />
        <span>正在加载购物车…</span>
      </div>
    </div>

    <p v-else-if="cart.error" class="load-error" role="alert">
      <Icon name="warning-circle" :size="14" />{{ cart.error }}
      <button class="lnk" type="button" @click="cart.refresh()">重试</button>
    </p>

    <div v-else-if="!cart.lines.length" class="card empty-card reveal">
      <div class="empty">
        <Icon name="cart-simple" :size="34" />
        <strong>购物车还是空的</strong>
        <span>先把日常喝的茶饮和家里要用的监测设备收进来，结算时会自动按店铺分组。</span>
        <div class="empty-act">
          <RouterLink to="/shop" class="btn primary sm">去逛商城</RouterLink>
          <RouterLink to="/health/assessment" class="btn ghost sm">按体质选品</RouterLink>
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
                <span class="tag tag-jade">{{ shopTag(g.shopType) }}</span>
                <span class="g-count num">{{ g.lines.length }} 种</span>
                <p class="g-total">
                  已选合计
                  <b class="price num"><i class="sym">¥</i>{{ yuan(groupSelectedTotal(g.lines)) }}</b>
                </p>
              </header>

              <ul class="lines">
                <li
                  v-for="l in g.lines"
                  :key="l.skuId"
                  class="line"
                  :class="{ off: !l.checked, dead: l.skuStatus !== 'on_sale' || l.productStatus !== 'on_sale' }"
                >
                  <button
                    type="button"
                    class="check"
                    :class="{ on: l.checked }"
                    role="checkbox"
                    :aria-checked="l.checked"
                    :aria-label="`选择 ${l.name}`"
                    :disabled="l.skuStatus !== 'on_sale' || l.productStatus !== 'on_sale'"
                    @click="cart.toggle(l.skuId)"
                  ></button>

                  <RouterLink class="media" :to="`/shop/product/${l.productId}`">
                    <img :src="lineImage(l)" :alt="l.imageAlt || l.name" loading="lazy" />
                  </RouterLink>

                  <div class="info">
                    <h3 class="lname">
                      <RouterLink :to="`/shop/product/${l.productId}`">{{ l.name }}</RouterLink>
                    </h3>
                    <p class="lspecs">{{ l.specText }}</p>
                    <p class="lmeta">
                      <span v-if="l.freeShipping" class="lmeta-tag">包邮</span>
                      <span v-if="num(l.priceDropAmount) > 0" class="lmeta-drop">
                        较加购时降 ¥{{ yuan(l.priceDropAmount) }}
                      </span>
                      <span v-if="l.skuStatus !== 'on_sale' || l.productStatus !== 'on_sale'" class="lmeta-off">
                        该规格已下架，请移除
                      </span>
                    </p>
                  </div>

                  <p class="cell price-cell">
                    <span class="lbl">单价</span>
                    <span class="price num"><i class="sym">¥</i>{{ yuan(l.price) }}</span>
                  </p>

                  <div class="cell qty-cell">
                    <span class="lbl">数量</span>
                    <div class="stepper">
                      <button
                        type="button"
                        class="stp"
                        :disabled="l.quantity <= 1"
                        :aria-label="`减少 ${l.name} 的数量`"
                        @click="cart.setQty(l.skuId, l.quantity - 1)"
                      >
                        <Icon name="minus" :size="13" />
                      </button>
                      <span class="qty num">{{ l.quantity }}</span>
                      <button
                        type="button"
                        class="stp"
                        :disabled="l.quantity >= l.stock"
                        :aria-label="`增加 ${l.name} 的数量`"
                        @click="cart.setQty(l.skuId, l.quantity + 1)"
                      >
                        <Icon name="plus" :size="13" />
                      </button>
                    </div>
                    <p v-if="l.stock <= lowStock" class="stock warn">仅剩 {{ l.stock }} 件</p>
                    <p v-else class="stock">库存充足</p>
                    <p v-if="l.quantity >= l.stock" class="stock cap">已达库存上限</p>
                  </div>

                  <p class="cell sub-cell">
                    <span class="lbl">小计</span>
                    <span class="price num sub"><i class="sym">¥</i>{{ yuan(lineSubtotal(l)) }}</span>
                  </p>

                  <div class="cell act-cell">
                    <span class="lbl">操作</span>
                    <div class="acts">
                      <button
                        type="button"
                        class="icon-btn"
                        :aria-label="`收藏 ${l.name}（保留购物车）`"
                        @click="moveToFavorite(l)"
                      >
                        <Icon name="star" :size="16" />
                      </button>
                      <button
                        type="button"
                        class="icon-btn"
                        :aria-label="`删除 ${l.name}`"
                        @click="removeLine(l)"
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
              <div class="b-acts">
                <button class="btn ghost sm" type="button" :disabled="busy" @click="confirmBulk">批量删除</button>
                <button class="btn ghost sm" type="button" :disabled="busy" @click="confirmPending">清空购物车</button>
              </div>
            </div>
          </div>
        </section>

        <aside class="cart-side">
          <section class="card coupon-card reveal" aria-label="优惠券">
            <h3 class="cb-title">优惠券</h3>
            <!-- v1.5 无券能力（8203）：只给降级文案，不渲染选择器 -->
            <p class="cb-none">暂无可用优惠券<span>优惠券功能本期未开通，不影响下单。</span></p>
          </section>

          <section class="card sum" aria-label="结算金额">
            <p class="s-count">已选 <b class="num">{{ cart.selectedCount }}</b> 件</p>

            <div v-if="gapToFree > 0" class="free-bar">
              <div class="fb-track" role="presentation">
                <i :style="{ width: `${freePercent}%` }"></i>
              </div>
              <p>
                满 {{ freeTarget }} 免运费，还差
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
              <div v-if="num(cart.data?.summary.pointDeductAmount) > 0">
                <dt>积分抵扣</dt>
                <dd class="num off">−¥{{ yuan(cart.data?.summary.pointDeductAmount) }}</dd>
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
            <p class="s-fine">最终运费与应付以下单预览（preview）为准</p>
          </section>
        </aside>
      </div>

      <section class="guess reveal">
        <header class="sec-head">
          <div>
            <h2>猜你喜欢</h2>
            <p>来自服务端推荐位（§4.2.2 `recommend`），已剔除购物车里的商品</p>
          </div>
          <RouterLink to="/shop/list" class="more">
            全部商品 <Icon name="arrow-right" :size="13" />
          </RouterLink>
        </header>
        <div v-if="recos.length" class="grid">
          <ProductCard v-for="p in recos" :key="p.id" :product="p" />
        </div>
        <p v-else class="no-rec">推荐位暂无可展示的商品。</p>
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

  &.dead {
    background: var(--surface-2);

    .media,
    .info {
      opacity: 0.55;
    }
  }
}

.load-error {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 12px 16px;
  border: 1px solid var(--trade-tint);
  border-radius: var(--radius-card);
  background: var(--surface);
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
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 6px;
    margin-top: 3px;
    color: var(--ink-3);
    font-size: 11.5px;
  }

  .lmeta-tag {
    padding: 1px 7px;
    border-radius: var(--radius-chip);
    background: var(--brand-tint);
    color: var(--brand);
    font-size: 11px;
  }

  .lmeta-drop {
    color: var(--trade);
  }

  .lmeta-off {
    color: var(--trade);
    font-weight: 600;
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
}

.cb-none {
  margin-top: 10px;
  padding: 10px 14px;
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  color: var(--ink-3);
  font-size: 12px;

  span {
    display: block;
    margin-top: 2px;
    font-size: 11.5px;
  }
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
