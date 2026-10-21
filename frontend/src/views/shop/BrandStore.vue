<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { brandShops, findShop, shopProducts } from '@/api/shop';
import type { BrandShop } from '@/types/shop';
import { useReveal } from '@/composables/useReveal';
import { compactCount } from '@/utils/format';

const route = useRoute();
const id = computed(() => String(route.params.id ?? ''));
const shop = computed<BrandShop | undefined>(() => findShop(id.value));

const goods = computed(() =>
  shop.value ? [...shopProducts(shop.value.id)].sort((a, b) => b.sold - a.sold) : []
);

const others = computed(() => brandShops.filter((s) => s.id !== id.value));

const follow = ref(false);
watch(id, () => {
  follow.value = false;
});

useReveal();
</script>

<template>
  <div class="container shop-page">
    <nav v-if="shop" class="crumbs" aria-label="面包屑">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink to="/shop/brand/sh-haiwu">入驻品牌</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span class="crumb-now">{{ shop.display }}</span>
    </nav>

    <div v-if="!shop" class="empty shop-empty">
      <Icon name="storefront" :size="32" />
      <strong>店铺不存在或已退出入驻</strong>
      <span>示例环境只保留了有限的几家品牌店。</span>
      <div class="se-acts">
        <RouterLink to="/shop/brand/sh-haiwu" class="btn primary sm">去海屋严选</RouterLink>
        <RouterLink to="/shop/list" class="btn ghost sm">全部商品</RouterLink>
      </div>
    </div>

    <template v-else>
      <!-- 店铺头图 -->
      <section class="hero reveal">
        <div class="hero-media">
          <img :src="shop.image" :alt="shop.imageAlt" />
          <span class="hero-tag">{{ shop.tag }}</span>
          <button
            class="hero-follow"
            type="button"
            :class="{ on: follow }"
            :aria-pressed="follow"
            @click="follow = !follow"
          >
            <Icon :name="follow ? 'check-circle' : 'plus'" :size="14" />
            <span>{{ follow ? '已关注' : '关注' }}</span>
          </button>
          <div class="hero-copy">
            <h1>{{ shop.display }}</h1>
            <p class="hc-line">{{ shop.tagline }}</p>
            <p class="hc-meta">
              <Icon name="map-pin" :size="12" />
              <span>{{ shop.place }}</span>
              <span class="dot"></span>
              <span>入驻于 {{ shop.since }} 年</span>
              <span class="dot"></span>
              <RouterLink
                v-if="goods.length"
                :to="`/shop/product/${goods[0].id}`"
                class="hc-link"
              >
                进店看商品
              </RouterLink>
            </p>
          </div>
        </div>

        <ul class="stats">
          <li>
            <b class="num st-fans">{{ compactCount(shop.followers) }}</b>
            <span>粉丝</span>
          </li>
          <li>
            <b class="num">{{ shop.positiveRate }}%</b>
            <span>好评率</span>
          </li>
          <li>
            <b class="num">{{ shop.shipHours }}</b>
            <span>平均发货（小时）</span>
          </li>
          <li>
            <b class="num">{{ goods.length }}</b>
            <span>在售 SKU</span>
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
            <p class="sc-note">演示数据，不提供真实证照查询。</p>
          </section>

          <section class="side-card card">
            <h2 class="sc-title">
              <Icon name="list-checks" :size="16" />
              购买须知
            </h2>
            <ul class="notices">
              <li v-for="n in shop.notices" :key="n">
                <span class="nt-dot"></span>
                <span>{{ n }}</span>
              </li>
            </ul>
            <RouterLink to="/ai/tongue" class="sc-cta">
              <Icon name="scan" :size="14" />
              <span>拍舌象，看这家店哪些适合你</span>
            </RouterLink>
          </section>

          <section class="side-card card">
            <h2 class="sc-title">
              <Icon name="stethoscope" :size="16" />
              店铺服务
            </h2>
            <ul class="svc-list">
              <li><span>发货</span><b>{{ shop.shipHours }} 小时内出库</b></li>
              <li><span>包邮</span><b>满 199 元</b></li>
              <li><span>退换</span><b>7 天无理由</b></li>
              <li><span>客服</span><b>9:00 至 21:00</b></li>
            </ul>
          </section>
        </aside>

        <!-- 右列：在售商品 -->
        <section class="main reveal">
          <header class="sec-head">
            <div>
              <h2>在售商品</h2>
              <p>
                共 <b class="num">{{ goods.length }}</b> 件，按月销从高到低排列
              </p>
            </div>
            <RouterLink to="/shop/list" class="main-more">
              全部商品 <Icon name="arrow-right" :size="13" />
            </RouterLink>
          </header>

          <div v-if="goods.length" class="goods-grid">
            <ProductCard v-for="p in goods" :key="p.id" :product="p" />
          </div>

          <div v-else class="empty shop-empty">
            <Icon name="package" :size="28" />
            <strong>这家店暂时没有可展示的商品</strong>
            <span>示例数据未给 {{ shop.name }} 配置 SKU。</span>
            <RouterLink to="/shop/list" class="btn primary sm">去全部商品</RouterLink>
          </div>
        </section>
      </div>

      <!-- 同类品牌 -->
      <section class="peer reveal">
        <header class="sec-head">
          <div>
            <h2>同类品牌</h2>
            <p>同样已备案资质，可直接进店</p>
          </div>
        </header>
        <ul class="peer-row">
          <li v-for="s in others" :key="s.id">
            <RouterLink :to="`/shop/brand/${s.id}`" class="peer-pill">
              <Icon name="storefront" :size="13" />
              <span>{{ s.name }}</span>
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

  &.on {
    background: var(--brand);
    border-color: transparent;
    color: var(--on-brand);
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

  .st-fans {
    color: var(--brand);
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
