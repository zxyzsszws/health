<script setup lang="ts">
/**
 * 店铺页（§4.3 `/shop/brand/:id`）。
 *
 * `:id` 现在是**数字主键字符串**（`ShopVO.id`），不再是 mock 的 `sh-haiwu` 语义 id。
 * 数据来源：`GET /shop/shop/{id}` + `GET /shop/shop/{id}/products` + `GET /shop/shop`（同类店铺）。
 * 「关注」在 v1.5 无能力（§7，`8202`）；「收藏店铺」走 community 的 shop 类型，两者文案分开。
 */
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { listShops, shopDetail, shopProducts } from '@/api/shop-api';
import { sceneFor } from '@/api/shop-assets';
import { errorMessage } from '@/api/http';
import { useReveal } from '@/composables/useReveal';
import { useFavorite } from '@/composables/useFavorite';
import { useUserStore } from '@/stores/user';
import { useCartStore } from '@/stores/cart';
import { useConfigStore } from '@/stores/config';
import type { ProductCardVO, ShopVO } from '@/types/shop-api';

const route = useRoute();
const router = useRouter();
const cart = useCartStore();
const config = useConfigStore();
const user = useUserStore();
useReveal();

/** 包邮门槛来自 SYS_CONFIG（§8.2），模板里不写死 199。 */
const freeShippingText = computed(() =>
  config.loaded ? `满 ${config.freeShippingThreshold} 元` : '满额包邮'
);

const id = computed(() => String(route.params.id ?? ''));

const shop = ref<ShopVO | null>(null);
const goods = ref<ProductCardVO[]>([]);
const total = ref(0);
const loading = ref(true);
const error = ref('');
const others = ref<ShopVO[]>([]);

async function load() {
  loading.value = true;
  error.value = '';
  shop.value = null;
  goods.value = [];
  try {
    const [detail, page] = await Promise.all([
      shopDetail(id.value),
      shopProducts(id.value, { sortBy: 'sales', page: 1, pageSize: 30 }),
    ]);
    shop.value = detail;
    goods.value = page.records;
    total.value = page.total;
  } catch (e) {
    error.value = errorMessage(e);
  } finally {
    loading.value = false;
  }
}

async function loadOthers() {
  try {
    const page = await listShops(1, 12);
    others.value = page.records.filter((s) => s.id !== id.value);
  } catch {
    others.value = [];
  }
}

/** 店铺主图同样是 R12「后端不下发图片」，按场景图轮转。 */
const heroImage = computed(() => sceneFor(0));

/** 关注（8202）无表；收藏（community 的 shop 类型）可用，两者不要混用文案。 */
const favorite = useFavorite('shop', () => id.value);

watch(
  id,
  () => {
    void load();
    void loadOthers();
    void favorite.refresh();
  },
  { immediate: true }
);

async function collect() {
  if (!user.loggedIn) {
    await router.push({ path: '/login', query: { redirect: route.fullPath } });
    return;
  }
  if (await favorite.toggle()) {
    cart.notify(favorite.active.value ? '已收藏店铺' : '已取消收藏');
  } else if (favorite.error.value) {
    cart.notify(favorite.error.value);
  }
}
</script>

<template>
  <div class="container shop-page">
    <nav class="crumbs" aria-label="面包屑">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span class="crumb-now">{{ shop?.displayName ?? '店铺详情' }}</span>
    </nav>

    <p v-if="error" class="load-error" role="alert">
      <Icon name="warning-circle" :size="14" />{{ error }}
      <button class="lnk" type="button" @click="load">重试</button>
    </p>

    <div v-else-if="loading" class="empty shop-empty" aria-busy="true">
      <Icon name="arrows-clockwise" :size="26" />
      <span>正在加载店铺…</span>
    </div>

    <div v-else-if="!shop" class="empty shop-empty">
      <Icon name="storefront" :size="32" />
      <strong>店铺不存在或已退出入驻</strong>
      <span>仅展示当前在营的自营店铺。</span>
      <div class="se-acts">
        <RouterLink to="/shop" class="btn primary sm">回商城首页</RouterLink>
        <RouterLink to="/shop/list" class="btn ghost sm">全部商品</RouterLink>
      </div>
    </div>

    <template v-else>
      <!-- 店铺头图 -->
      <section class="hero reveal">
        <div class="hero-media">
          <img :src="heroImage" :alt="`${shop.displayName} 场景图`" />
          <span class="hero-tag">{{ shop.shopType === 'self' ? '自营' : '入驻' }}</span>
          <button class="hero-follow" type="button" :aria-pressed="favorite.active.value" :disabled="favorite.busy.value" @click="collect">
            <Icon :name="favorite.active.value ? 'star' : 'plus'" :size="14" :weight="favorite.active.value ? 'fill' : 'regular'" />
            <span>{{ favorite.active.value ? '已收藏' : '收藏店铺' }}</span>
          </button>
          <div class="hero-copy">
            <h1>{{ shop.displayName }}</h1>
            <p class="hc-line">{{ shop.tagline }}</p>
            <p class="hc-meta">
              <Icon name="map-pin" :size="12" />
              <span>{{ shop.place }}</span>
              <span class="dot"></span>
              <span>入驻于 {{ shop.sinceYear }} 年</span>
              <span class="dot"></span>
              <RouterLink v-if="goods.length" :to="`/shop/product/${goods[0].id}`" class="hc-link">
                进店看商品
              </RouterLink>
            </p>
          </div>
        </div>

        <ul class="stats">
          <li>
            <b class="num">{{ shop.positiveRate }}%</b>
            <span>好评率</span>
          </li>
          <li>
            <b class="num">{{ shop.shipHours }}</b>
            <span>平均发货（小时）</span>
          </li>
          <li>
            <b class="num">{{ total }}</b>
            <span>在售商品</span>
          </li>
        </ul>
      </section>

      <div class="shop-body">
        <!-- 左列：资质与须知 -->
        <aside class="side reveal">
          <section class="side-card card">
            <h2 class="sc-title">
              <Icon name="seal-check" :size="16" />
              资质与备案
            </h2>
            <ul class="quals">
              <li v-for="q in shop.qualifications" :key="q.label">
                <Icon name="seal-check" :size="15" />
                <span class="ql">{{ q.label }}</span>
                <em class="qv num">{{ q.value }}</em>
              </li>
            </ul>
            <p v-if="!shop.qualifications.length" class="sc-note">该店未上传资质信息。</p>
            <p v-else class="sc-note">资质信息由店铺填报，当前版本不提供证照原件核验。</p>
          </section>

          <section class="side-card card">
            <h2 class="sc-title">
              <Icon name="list-checks" :size="16" />
              购买须知
            </h2>
            <ul class="notices">
              <li v-for="(n, i) in shop.notices" :key="i">
                <span class="nt-dot"></span>
                <span>{{ n }}</span>
              </li>
            </ul>
            <RouterLink to="/health/assessment" class="sc-cta">
              <Icon name="scan" :size="14" />
              <span>完成体质自评，查看体质化选品</span>
            </RouterLink>
          </section>

          <section class="side-card card">
            <h2 class="sc-title">
              <Icon name="stethoscope" :size="16" />
              店铺服务
            </h2>
            <ul class="svc-list">
              <li><span>发货</span><b>{{ shop.shipHours }} 小时内出库</b></li>
              <li><span>包邮</span><b>{{ freeShippingText }}</b></li>
              <li><span>退换</span><b>售后未开通</b></li>
              <li><span>客服</span><b>在线客服未开通</b></li>
            </ul>
          </section>
        </aside>

        <!-- 右列：在售商品 -->
        <section class="main reveal">
          <header class="sec-head">
            <div>
              <h2>在售商品</h2>
              <p>共 <b class="num">{{ total }}</b> 件，按月销从高到低排列</p>
            </div>
            <RouterLink :to="`/shop/list?shopId=${shop.id}`" class="main-more">
              全部商品 <Icon name="arrow-right" :size="13" />
            </RouterLink>
          </header>

          <div v-if="goods.length" class="goods-grid">
            <ProductCard v-for="p in goods" :key="p.id" :product="p" />
          </div>

          <div v-else class="empty shop-empty">
            <Icon name="package" :size="28" />
            <strong>这家店暂时没有在售商品</strong>
            <span>可稍后再来，或先浏览全部商品。</span>
            <RouterLink to="/shop/list" class="btn primary sm">去全部商品</RouterLink>
          </div>
        </section>
      </div>

      <!-- 同类店铺 -->
      <section v-if="others.length" class="peer reveal">
        <header class="sec-head">
          <div>
            <h2>其他店铺</h2>
            <p>同样已备案资质，可直接进店</p>
          </div>
        </header>
        <ul class="peer-row">
          <li v-for="s in others" :key="s.id">
            <RouterLink :to="`/shop/brand/${s.id}`" class="peer-pill">
              <Icon name="storefront" :size="13" />
              <span>{{ s.displayName }}</span>
              <em class="num">{{ s.positiveRate }}%</em>
            </RouterLink>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>

<style scoped lang="scss">
.shop-page {
  display: grid;
  gap: 18px;

  > * {
    min-width: 0;
  }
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
    flex: none;
  }

  .crumb-now {
    color: var(--ink-2);
    min-width: 0;
    max-width: 26ch;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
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

/* ---------- hero ---------- */
.hero {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
  box-shadow: var(--shadow-sm);
}

.hero-media {
  position: relative;
  aspect-ratio: 16 / 9;
  background: var(--surface-3);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

/* 遮罩与 ShopHome 的 .brand-copy 保持一致 */
.hero-copy {
  position: absolute;
  inset: auto 0 0 0;
  display: grid;
  gap: 4px;
  padding: 40px 24px 20px;
  background: linear-gradient(to top, rgba(6, 18, 30, 0.88), rgba(6, 18, 30, 0));

  h1 {
    color: var(--on-strong);
    font-size: 27px;
    font-weight: 700;
    line-height: 1.28;
    letter-spacing: -0.01em;
  }
}

.hc-line {
  color: rgba(241, 246, 252, 0.86);
  font-size: 13px;
  line-height: 1.5;
  max-width: 62ch;
}

.hc-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  margin-top: 2px;
  color: rgba(241, 246, 252, 0.72);
  font-size: 11.5px;

  :deep(svg) {
    color: var(--on-strong-dim);
  }

  .dot {
    width: 3px;
    height: 3px;
    border-radius: 50%;
    background: rgba(241, 246, 252, 0.4);
  }
}

.hc-link {
  color: var(--on-strong-dim);
  font-weight: 600;

  &:hover {
    text-decoration: underline;
  }
}

.hero-tag {
  position: absolute;
  top: 14px;
  left: 14px;
  padding: 3px 10px;
  border-radius: var(--radius-pill);
  background: rgba(6, 18, 30, 0.78);
  color: var(--on-strong);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.01em;
}

.hero-follow {
  position: absolute;
  top: 12px;
  right: 14px;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 32px;
  padding: 0 15px;
  border: 1px solid rgba(241, 246, 252, 0.42);
  border-radius: var(--radius-pill);
  background: rgba(6, 18, 30, 0.55);
  color: var(--on-strong);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.2s, border-color 0.2s, transform 0.18s var(--ease);

  &:hover {
    background: rgba(6, 18, 30, 0.74);
  }

  &:active {
    transform: scale(0.97);
  }
}

.stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  border-top: 1px solid var(--line);

  li {
    display: grid;
    gap: 2px;
    padding: 13px 16px;
    border-left: 1px solid var(--line);

    &:first-child {
      border-left: 0;
    }
  }

  b {
    font-size: 19px;
    font-weight: 700;
    line-height: 1.2;
  }

  span {
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

/* ---------- body ---------- */
.shop-body {
  display: grid;
  grid-template-columns: 264px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.side {
  position: sticky;
  top: 62px;
  display: grid;
  gap: 14px;
}

.side-card {
  padding: 16px;
}

.sc-title {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 12px;
  font-size: 14px;
  font-weight: 700;

  :deep(svg) {
    color: var(--brand);
  }
}

.quals {
  display: grid;
  gap: 9px;

  li {
    display: grid;
    grid-template-columns: auto minmax(0, 1fr) auto;
    align-items: center;
    gap: 8px;
    padding-bottom: 9px;
    border-bottom: 1px solid var(--line);
    font-size: 12.5px;

    &:last-child {
      padding-bottom: 0;
      border-bottom: 0;
    }

    :deep(svg) {
      color: var(--brand);
    }
  }

  .qv {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11px;
  }
}

.sc-note {
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--ink-3);
  font-size: 11.5px;
}

.notices {
  display: grid;
  gap: 8px;
  font-size: 12.5px;
  color: var(--ink-2);
  line-height: 1.6;

  li {
    display: grid;
    grid-template-columns: auto 1fr;
    gap: 9px;
  }

  .nt-dot {
    width: 5px;
    height: 5px;
    margin-top: 8px;
    border-radius: 50%;
    background: var(--brand);
  }
}

.sc-cta {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-top: 14px;
  padding: 10px 12px;
  border: 1px solid var(--brand-line);
  border-radius: var(--radius-md);
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 12px;
  font-weight: 600;

  &:hover {
    background: color-mix(in srgb, var(--brand) 12%, transparent);
  }
}

.svc-list {
  display: grid;
  gap: 8px;
  font-size: 12.5px;

  li {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding-bottom: 8px;
    border-bottom: 1px dashed var(--line-2);

    &:last-child {
      padding-bottom: 0;
      border-bottom: 0;
    }

    span {
      color: var(--ink-3);
    }

    b {
      font-weight: 600;
    }
  }
}

/* ---------- goods ---------- */
.main {
  min-width: 0;
}

.main-more {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex: none;
  color: var(--ink-3);
  font-size: 12.5px;

  &:hover {
    color: var(--brand);
  }
}

.goods-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  align-items: start;
}

/* ---------- peers ---------- */
.peer {
  padding-top: 8px;
  border-top: 1px solid var(--line);
}

.peer-row {
  display: flex;
  flex-wrap: wrap;
  gap: 9px;
}

.peer-pill {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 15px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  background: var(--surface);
  color: var(--ink-2);
  font-size: 12.5px;
  transition: border-color 0.2s, color 0.2s, transform 0.18s var(--ease);

  :deep(svg) {
    color: var(--brand);
  }

  em {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }

  &:hover {
    border-color: var(--brand);
    color: var(--brand);
    transform: translateY(-2px);
  }
}

/* ---------- empty ---------- */
.shop-empty {
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  background: var(--surface);

  :deep(svg) {
    color: var(--ink-3);
  }

  span {
    max-width: 36ch;
  }
}

.se-acts {
  display: flex;
  gap: 8px;
  margin-top: 4px;
}

/* ---------- responsive ---------- */
@media (max-width: 1080px) {
  .goods-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 900px) {
  .shop-body {
    grid-template-columns: minmax(0, 1fr);
  }

  .side {
    position: static;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .hero-media {
    aspect-ratio: 4 / 3;
  }

  .hero-copy {
    padding: 30px 16px 14px;

    h1 {
      font-size: 21px;
    }
  }

  .stats {
    grid-template-columns: repeat(2, 1fr);

    li:nth-child(3) {
      border-left: 0;
    }

    li:nth-child(n + 3) {
      border-top: 1px solid var(--line);
    }
  }

  .side {
    grid-template-columns: minmax(0, 1fr);
  }

  .hero-follow {
    top: auto;
    bottom: 14px;
    right: 16px;
  }
}

@media (max-width: 460px) {
  .goods-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
