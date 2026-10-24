<script setup lang="ts">
/**
 * 商城首页（§8.1 `/shop`）。
 *
 * 数据来源全部切真：
 * - Banner 为静态内容；快捷入口 key 跟随 home-config；套组为空时不制造搭配或合计价。
 * - 楼层标题与分类 id 来自 `GET /shop/product/home-config`，楼层商品走 `GET /shop/product?categoryId=`。
 * - 「猜你喜欢」走 `GET /shop/product/recommend`，加载更多退化为按页追加列表。
 * - 入驻品牌走 `GET /shop/shop`（v1.5 种子 1 家），跳转用数字主键。
 *
 * §8.2 删除项：`findProduct(id)` 查表、`products.filter(category !== ...)` 的本地分楼层、
 * `shopForProduct` 品牌名匹配——全部改由后端 id 驱动。
 */
import { computed, onMounted, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import CategoryRail from '@/components/CategoryRail.vue';
import BannerCarousel from '@/components/BannerCarousel.vue';
import { promoTiles, quickEntries } from '@/api/shop';
import { constitutionKit, homeConfig, listProducts, listShops, recommend } from '@/api/shop-api';
import { sceneFor } from '@/api/shop-assets';
import { errorMessage } from '@/api/http';
import { getLatestAnalysis } from '@/api/ai';
import type { TongueAnalysis } from '@/types/ai';
import { useReveal } from '@/composables/useReveal';
import { useCartStore } from '@/stores/cart';
import { useUserStore } from '@/stores/user';
import type { HomeFloorVO, ProductCardVO, ShopVO } from '@/types/shop-api';

const user = useUserStore();
const cart = useCartStore();
const latestAnalysis = ref<TongueAnalysis | null>(null);
const analysisError = ref('');
useReveal();

const orderShortcuts = [
  { label: '待付款', icon: 'clock', to: '/user/orders?status=pending_pay' },
  { label: '待发货', icon: 'package', to: '/user/orders?status=pending_ship' },
  { label: '待收货', icon: 'truck', to: '/user/orders?status=pending_recv' },
  { label: '全部订单', icon: 'list-checks', to: '/user/orders' },
];

/** 首层快捷词必须能在 `keyword` 模糊匹配（name + subtitle）下命中商品，否则会跳到空列表。 */
const floorKeywords = ['陈皮', '枸杞', '足浴', '灵芝', '血压'];

/* ---------- 楼层：标题 + 分类 id 由 home-config 下发 ---------- */
const floors = ref<HomeFloorVO[]>([]);
const floorProducts = ref<ProductCardVO[][]>([]);
const homeLoading = ref(true);
const homeError = ref('');
const entryKeys = ref<string[]>([]);
const shownEntries = computed(() => quickEntries.filter(entry => entryKeys.value.includes(entry.key)));
const kitProducts = ref<ProductCardVO[]>([]);
const kitLoading = ref(true);
const kitError = ref('');
async function loadKits() {
  kitLoading.value = true; kitError.value = '';
  try { kitProducts.value = await constitutionKit(); }
  catch (e) { kitError.value = errorMessage(e); }
  finally { kitLoading.value = false; }
}

async function loadFloors() {
  homeLoading.value = true;
  homeError.value = '';
  try {
    const config = await homeConfig();
    entryKeys.value = config.quickEntries ?? [];
    floors.value = config.floors ?? [];
    floorProducts.value = await Promise.all(
      floors.value.map((f) =>
        f.categoryIds.length
          ? Promise.all(f.categoryIds.map(categoryId => listProducts({ categoryId, page: 1, pageSize: 5 })))
              .then(pages => [...new Map(pages.flatMap(p => p.records).map(p => [p.id, p])).values()].slice(0, 5))
          : Promise.resolve([])
      )
    );
  } catch (e) {
    homeError.value = errorMessage(e);
  } finally {
    homeLoading.value = false;
  }
}

/* ---------- 猜你喜欢：recommend 起步，之后按页追加 ---------- */
const FEED_PAGE_SIZE = 10;
const feed = ref<ProductCardVO[]>([]);
const feedTotal = ref(0);
const feedPage = ref(0);
const feedLoading = ref(true);
const feedMore = ref(false);
const feedError = ref('');

async function loadFeed() {
  feedLoading.value = true;
  feedError.value = '';
  feedPage.value = 0;
  try {
    const first = await recommend(8);
    feed.value = first;
    // recommend 没有 total，用列表总数决定「还有没有」
    const page = await listProducts({ page: 1, pageSize: 1 });
    feedTotal.value = page.total;
  } catch (e) {
    feed.value = [];
    feedTotal.value = 0;
    feedError.value = errorMessage(e);
  } finally {
    feedLoading.value = false;
  }
}

const feedEnd = computed(() => !feedLoading.value && feed.value.length >= feedTotal.value);

async function loadMore() {
  if (feedMore.value || feedEnd.value) return;
  feedMore.value = true;
  try {
    const nextPage = feedPage.value + 1;
    const page = await listProducts({ page: nextPage, pageSize: FEED_PAGE_SIZE });
    feedPage.value = nextPage;
    feedTotal.value = page.total;
    const seen = new Set(feed.value.map((p) => p.id));
    const fresh = page.records.filter((p) => !seen.has(p.id));
    feed.value = [...feed.value, ...fresh];
    // 追加到空页说明已经没有更多，直接标记到底
    if (!page.records.length) feedTotal.value = feed.value.length;
  } catch (e) {
    cart.notify(errorMessage(e));
  } finally {
    feedMore.value = false;
  }
}

/* ---------- 入驻品牌：GET /shop/shop ---------- */
const shops = ref<ShopVO[]>([]);

async function loadShops() {
  try {
    const page = await listShops(1, 8);
    shops.value = page.records;
  } catch {
    shops.value = [];
  }
}

onMounted(() => {
  if (user.loggedIn) {
    void getLatestAnalysis().then((value) => { latestAnalysis.value = value; })
      .catch((e) => { analysisError.value = errorMessage(e); });
  }
  void loadKits();
  void loadFloors();
  void loadFeed();
  void loadShops();
});
</script>

<template>
  <div class="container home">
    <section class="hero">
      <CategoryRail />
      <div class="hero-stage"><BannerCarousel /></div>
      <aside class="service">
        <div class="service-user">
          <span class="avatar"><img v-if="user.profile?.avatarUrl" :src="user.profile.avatarUrl" alt="头像" style="width:100%;height:100%;object-fit:cover;border-radius:inherit" /><template v-else>{{ user.nickname.slice(0, 1) || '?' }}</template></span>
          <div class="service-id">
            <p class="service-name">你好，{{ user.nickname }}</p>
            <p class="service-sub">{{ user.level }} · <span class="num">{{ user.points }}</span> 积分</p>
          </div>
          <RouterLink v-if="!user.loggedIn" class="btn ghost sm sign" to="/login">登录</RouterLink>
        </div>

        <div class="service-orders">
          <RouterLink v-for="o in orderShortcuts" :key="o.label" :to="o.to" class="shortcut">
            <Icon :name="o.icon" :size="19" />
            <span>{{ o.label }}</span>
          </RouterLink>
        </div>

        <div class="service-tongue">
          <template v-if="latestAnalysis">
            <p class="st-lead">上次自评 {{ latestAnalysis.analyzedAt.slice(5, 10) }}</p>
            <p class="st-main">{{ latestAnalysis.syndrome }}</p>
          </template>
          <p v-else class="st-meta">{{ analysisError || (user.loggedIn ? '尚无体质自评报告' : '登录后查看体质报告') }}</p>
          <RouterLink to="/ai/tongue" class="btn primary sm block">体质自评</RouterLink>
        </div>

        <div class="service-help">
          <Icon name="stethoscope" :size="15" />
          <span>在线问诊与客服会话尚未开放</span>
        </div>
      </aside>
    </section>

    <section class="entries card">
      <RouterLink v-for="e in shownEntries" :key="e.key" :to="e.to" class="entry">
        <span class="entry-icon"><Icon :name="e.icon" :size="20" /></span>
        <span class="entry-label">{{ e.label }}</span>
        <em v-if="e.hint">{{ e.hint }}</em>
      </RouterLink>
    </section>

    <p v-if="homeError" class="home-error" role="alert">
      <Icon name="warning-circle" :size="14" />{{ homeError }}
      <button class="lnk" type="button" @click="loadFloors">重试</button>
    </p>

    <section
      v-for="(floor, idx) in floors"
      :key="floor.title"
      class="floor reveal"
      :aria-busy="homeLoading"
    >
      <header class="floor-head">
        <div>
          <h2>{{ floor.title }}</h2>
          <p>{{ idx === 1 ? '查看家用监测商品，读数需手工录入健康档案' : '商品信息与价格以服务端实时数据为准' }}</p>
        </div>
        <ul v-if="idx === 0" class="floor-keys">
          <li v-for="k in floorKeywords" :key="k">
            <RouterLink :to="`/shop/list?q=${k}`">{{ k }}</RouterLink>
          </li>
        </ul>
        <RouterLink
          :to="idx === 1 ? '/health' : `/shop/list?cat=${floor.categoryIds[0]}`"
          class="floor-more"
        >
          {{ idx === 1 ? '我的档案' : '查看全部' }} <Icon name="arrow-right" :size="14" />
        </RouterLink>
      </header>

      <div class="floor-body" :class="idx === 1 ? 'two' : 'one'">
        <article v-if="idx === 0" class="promo">
          <img :src="promoTiles.tcm" alt="石板上的中药材与青瓷茶器" />
          <div class="promo-copy">
            <h3>节气食养，按需选择</h3>
            <p>陈皮、黄芪、枸杞等常备食材，规格与价格以商品页为准。</p>
            <RouterLink to="/shop/list?cat=2" class="btn sm ghost block">看药食同源</RouterLink>
          </div>
        </article>

        <article v-else class="connect">
          <h3>手工记录，查看趋势</h3>
          <ol>
            <li><span class="step">1</span>使用设备完成测量</li>
            <li><span class="step">2</span>手工录入体征记录</li>
            <li><span class="step">3</span>在档案中查看历史趋势</li>
          </ol>
          <p class="connect-note">设备直连、自动同步与短信预警尚未开放。</p>
        </article>

        <ProductCard v-for="p in floorProducts[idx] ?? []" :key="p.id" :product="p" />
      </div>

      <p v-if="!homeLoading && !(floorProducts[idx] ?? []).length" class="floor-empty">
        该楼层暂无在售商品。
      </p>
    </section>

    <section class="kits reveal">
      <header class="sec-head">
        <div>
          <h2>按体质选品</h2>
          <p>套组数据由后端下发；暂未配置时，可浏览在售单品或查看体质自评。</p>
        </div>
      </header>
      <p v-if="kitLoading" role="status">正在加载套组…</p>
      <p v-else-if="kitError" role="alert">{{ kitError }} <button class="btn ghost sm" @click="loadKits">重试</button></p>
      <div v-else-if="kitProducts.length" class="feed-grid"><ProductCard v-for="p in kitProducts" :key="p.id" :product="p" /></div>
      <p v-else class="floor-empty">体质套组暂未开放，不提供固定搭配或套组优惠。<RouterLink to="/shop/list">浏览在售单品</RouterLink></p>
    </section>

    <section v-if="shops.length" class="brands reveal">
      <header class="sec-head">
        <div>
          <h2>入驻店铺</h2>
          <p>店铺信息与在售商品由服务端提供</p>
        </div>
        <RouterLink v-if="shops.length === 1" :to="`/shop/brand/${shops[0].id}`" class="floor-more">
          进入店铺 <Icon name="arrow-right" :size="14" />
        </RouterLink>
      </header>
      <ul class="brand-grid">
        <li v-for="(s, i) in shops" :key="s.id">
          <RouterLink :to="`/shop/brand/${s.id}`" class="brand-cell">
            <img :src="sceneFor(i)" :alt="`${s.displayName} 场景图`" loading="lazy" />
            <span class="brand-tag">{{ s.shopType === 'self' ? '自营' : '入驻' }}</span>
            <span class="brand-copy">
              <strong>{{ s.displayName }}</strong>
              <em>{{ s.tagline }}</em>
            </span>
          </RouterLink>
        </li>
      </ul>
    </section>

    <section class="feed reveal">
      <header class="sec-head">
        <div>
          <h2>猜你喜欢</h2>
          <p>平台在售商品推荐；当前不根据个人健康数据自动选品</p>
        </div>
        <RouterLink to="/ai/tongue" class="floor-more">
          体质自评 <Icon name="arrow-right" :size="14" />
        </RouterLink>
      </header>

      <div v-if="feedLoading" class="feed-grid" aria-busy="true">
        <div v-for="n in 8" :key="n" class="skel-card">
          <div class="skeleton skel-media"></div>
          <div class="skel-lines">
            <i class="skeleton"></i>
            <i class="skeleton"></i>
            <i class="skeleton short"></i>
          </div>
        </div>
      </div>

      <div v-else-if="feed.length" class="feed-grid">
        <ProductCard v-for="p in feed" :key="p.id" :product="p" />
      </div>

      <p v-else-if="feedError" class="feed-empty" role="alert">{{ feedError }} <button class="btn ghost sm" @click="loadFeed">重试</button></p>
      <p v-else class="feed-empty">暂无推荐商品。</p>

      <p v-if="feed.length" class="feed-foot">
        <button v-if="!feedEnd" class="btn ghost" type="button" :disabled="feedMore" @click="loadMore">
          {{ feedMore ? '加载中…' : '加载更多' }}
        </button>
        <span v-else>已经到底，共 {{ feed.length }} 件在售商品</span>
      </p>
    </section>
  </div>
</template>

<style scoped lang="scss">
.home {
  display: grid;
  gap: 26px;

  /* 横向滚动轨道的 min-content 会把整页撑宽，这里切断自动最小尺寸 */
  > * {
    min-width: 0;
  }
}

.home-error {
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
  display: grid;
  grid-template-columns: 216px minmax(0, 1fr) 244px;
  gap: 14px;
  padding-top: 4px;
}

.hero-stage {
  min-width: 0;
}

.service {
  display: grid;
  grid-template-rows: auto auto 1fr auto;
  gap: 10px;
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
}

.service-user {
  display: grid;
  grid-template-columns: auto 1fr;
  align-items: center;
  gap: 10px;

  .avatar {
    display: grid;
    place-items: center;
    width: 38px;
    height: 38px;
    border-radius: var(--radius-pill);
    background: var(--brand);
    color: var(--on-brand);
    font-size: 17px;
    font-weight: 700;
  }

  .sign {
    grid-column: 2;
    justify-self: start;
  }
}

.service-name {
  font-size: 14px;
  font-weight: 600;
}

.service-sub {
  color: var(--ink-3);
  font-size: 12px;
}

.service-orders {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 4px;
  padding: 6px 0;
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
}

.shortcut {
  display: grid;
  justify-items: center;
  gap: 3px;
  padding: 6px 0;
  border-radius: var(--radius-sm);
  color: var(--ink-2);
  font-size: 11px;

  :deep(svg) {
    color: var(--ink-3);
  }

  &:hover {
    background: var(--brand-tint);
    color: var(--brand);

    :deep(svg) {
      color: var(--brand);
    }
  }
}

.service-tongue {
  align-self: start;
  padding: 12px;
  border-radius: var(--radius-md);
  background: var(--brand-tint);
  border: 1px solid var(--brand-line);

  .st-lead {
    color: var(--ink-3);
    font-size: 11.5px;
  }

  .st-main {
    margin: 2px 0 4px;
    color: var(--brand);
    font-size: 15px;
    font-weight: 700;
  }

  .st-meta {
    margin-bottom: 10px;
    color: var(--ink-2);
    font-size: 11.5px;
  }
}

.service-help {
  display: flex;
  align-items: center;
  gap: 7px;
  color: var(--ink-3);
  font-size: 11.5px;

  :deep(svg) {
    color: var(--brand);
  }
}

.btn.block {
  width: 100%;
}

/* ---------- quick entries ---------- */
.entries {
  display: grid;
  grid-template-columns: repeat(8, 1fr);
  padding: 14px 8px;
}

.entry {
  display: grid;
  justify-items: center;
  gap: 4px;
  padding: 8px 4px;
  border-radius: var(--radius-md);
  text-align: center;
  transition: background 0.2s;

  &:hover {
    background: var(--brand-tint);

    .entry-icon {
      background: var(--brand);
      color: var(--on-brand);
    }
  }
}

.entry-icon {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: var(--radius-pill);
  background: var(--surface-2);
  color: var(--brand);
  transition: background 0.2s, color 0.2s;
}

.entry-label {
  font-size: 12.5px;
  font-weight: 600;
}

.entry em {
  font-style: normal;
  color: var(--brand);
  font-size: 10.5px;
}

/* ---------- floors ---------- */
.floor-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 14px;
  padding-bottom: 10px;
  border-bottom: 2px solid var(--brand);

  h2 {
    font-size: 22px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }

  p {
    color: var(--ink-3);
    font-size: 12.5px;
  }
}

.floor-keys {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;

  a {
    display: block;
    padding: 4px 12px;
    border: 1px solid var(--line);
    border-radius: var(--radius-pill);
    background: var(--surface);
    color: var(--ink-2);
    font-size: 12.5px;

    &:hover {
      border-color: var(--brand);
      color: var(--brand);
    }
  }
}

.floor-more {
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

.floor-body {
  display: grid;
  gap: 14px;

  &.one {
    grid-template-columns: 1.1fr repeat(4, 1fr);
  }

  &.two {
    grid-template-columns: 1fr repeat(3, 1fr);
  }

  &[aria-busy='true'] {
    opacity: 0.55;
  }
}

.floor-empty {
  margin-top: 10px;
  color: var(--ink-3);
  font-size: 12.5px;
}

.promo {
  display: grid;
  grid-template-rows: 1fr auto;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);

  img {
    width: 100%;
    height: 100%;
    min-height: 150px;
    object-fit: cover;
  }
}

.promo-copy {
  display: grid;
  gap: 6px;
  padding: 14px;

  h3 {
    font-size: 16px;
    font-weight: 700;
  }

  p {
    color: var(--ink-3);
    font-size: 12px;
    line-height: 1.55;
  }
}

.connect {
  display: grid;
  align-content: start;
  gap: 12px;
  padding: 18px;
  border-radius: var(--radius-card);
  background: var(--brand);
  color: var(--on-brand);

  h3 {
    font-size: 18px;
    font-weight: 700;
  }

  ol {
    display: grid;
    gap: 8px;
    font-size: 13px;
  }

  li {
    display: flex;
    align-items: center;
    gap: 9px;
    opacity: 0.92;
  }

  .step {
    display: grid;
    place-items: center;
    width: 20px;
    height: 20px;
    border-radius: var(--radius-pill);
    background: rgba(255, 255, 255, 0.16);
    font-size: 11px;
    font-weight: 700;
  }
}

.connect-note {
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid rgba(255, 255, 255, 0.2);
  font-size: 11.5px;
  opacity: 0.8;
}

/* ---------- kits (horizontal snap) ---------- */
.drag-hint {
  color: var(--ink-3);
  font-size: 12px;
  white-space: nowrap;
}

.kit-track {
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: minmax(258px, 1fr);
  gap: 14px;
  overflow-x: auto;
  padding-bottom: 10px;
  scroll-snap-type: x mandatory;
  scrollbar-width: thin;
  scrollbar-color: var(--line-2) transparent;

  &::-webkit-scrollbar {
    height: 6px;
  }

  &::-webkit-scrollbar-track {
    background: transparent;
  }

  &::-webkit-scrollbar-thumb {
    border-radius: var(--radius-pill);
    background: var(--line-2);
  }

  &::-webkit-scrollbar-thumb:hover {
    background: var(--brand-line);
  }

  &::-webkit-scrollbar-button {
    display: none;
  }

  > li {
    scroll-snap-align: start;
  }
}

.kit {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
}

.kit-icon {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: var(--radius-md);
  background: var(--brand-tint);
  color: var(--brand);
}

.kit h3 {
  font-size: 16px;
  font-weight: 700;
}

.kit-line {
  color: var(--ink-3);
  font-size: 12.5px;
  line-height: 1.55;
}

.kit-items {
  display: flex;
  gap: 6px;
  margin: 4px 0;

  li {
    width: 42px;
    height: 42px;
    border-radius: var(--radius-sm);
    overflow: hidden;
    background: var(--surface-3);

    img {
      width: 100%;
      height: 100%;
      object-fit: cover;
    }
  }
}

.kit-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid var(--line);

  .kit-sum {
    font-size: 11.5px;
    color: var(--ink-3);

    .price {
      font-size: 15px;
    }
  }
}

/* ---------- brands ---------- */
.brand-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.brand-cell {
  position: relative;
  display: block;
  overflow: hidden;
  aspect-ratio: 16 / 10;
  border-radius: var(--radius-card);
  background: var(--surface-3);
  box-shadow: var(--shadow-sm);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    transition: transform 0.6s var(--ease);
  }

  &:hover img {
    transform: scale(1.05);
  }
}

.brand-tag {
  position: absolute;
  top: 10px;
  left: 10px;
  padding: 3px 9px;
  border-radius: var(--radius-pill);
  background: rgba(6, 18, 30, 0.78);
  color: var(--on-strong);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.01em;
}

.brand-copy {
  position: absolute;
  inset: auto 0 0 0;
  display: grid;
  gap: 2px;
  padding: 26px 14px 13px;
  background: linear-gradient(to top, rgba(6, 18, 30, 0.88), rgba(6, 18, 30, 0));

  strong {
    color: var(--on-strong);
    font-size: 16px;
    font-weight: 700;
    line-height: 1.3;
  }

  em {
    color: rgba(241, 246, 252, 0.84);
    font-style: normal;
    font-size: 12px;
    line-height: 1.4;
  }
}

/* ---------- recommend waterfall ---------- */
.feed-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 14px;
  align-items: start;
}

.feed-empty {
  padding: 30px 0;
  color: var(--ink-3);
  font-size: 12.5px;
  text-align: center;
}

.skel-card {
  display: grid;
  gap: 10px;
  padding: 10px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
}

.skel-media {
  aspect-ratio: 1 / 1;
}

.skel-lines {
  display: grid;
  gap: 8px;

  i {
    height: 12px;
    border-radius: var(--radius-chip);

    &.short {
      width: 52%;
    }
  }
}

.feed-foot {
  display: grid;
  place-items: center;
  gap: 8px;
  margin-top: 20px;
  color: var(--ink-3);
  font-size: 12.5px;

  .btn {
    min-width: 180px;
  }

  .btn:disabled {
    opacity: 0.6;
  }
}

/* ---------- responsive ---------- */
@media (max-width: 1280px) {
  .floor-body.one {
    grid-template-columns: repeat(3, 1fr);

    .promo {
      grid-column: span 3;
    }
  }

  .feed-grid {
    grid-template-columns: repeat(4, 1fr);
  }
}

@media (max-width: 1080px) {
  .hero {
    grid-template-columns: minmax(0, 1fr) 240px;
  }

  .entries {
    grid-template-columns: repeat(4, 1fr);
    row-gap: 6px;
  }

  .floor-body.two {
    grid-template-columns: repeat(2, 1fr);

    .connect {
      grid-column: span 2;
    }
  }
}

@media (max-width: 860px) {
  .hero {
    grid-template-columns: minmax(0, 1fr);
  }

  .service {
    grid-template-rows: none;
  }

  .feed-grid {
    grid-template-columns: repeat(3, 1fr);
  }

  .floor-keys {
    display: none;
  }

  .brand-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .home {
    gap: 20px;
  }

  .floor-body.one,
  .floor-body.two {
    grid-template-columns: repeat(2, 1fr);
  }

  .floor-body.one .promo,
  .floor-body.two .connect {
    grid-column: span 2;
  }

  .feed-grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .entries {
    grid-template-columns: repeat(4, 1fr);
  }

  .service-orders {
    grid-template-columns: repeat(4, 1fr);
  }
}

@media (max-width: 420px) {
  .floor-body.one,
  .floor-body.two,
  .feed-grid {
    grid-template-columns: 1fr;
  }
}
</style>
