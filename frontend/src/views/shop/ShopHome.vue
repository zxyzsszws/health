<script setup lang="ts">
/**
 * 商城首页（§8.1 `/shop`）。
 *
 * <p>只承担商城职责：分类/Banner/快捷入口/楼层/店铺/推荐。账户相关的「你好 xxx、积分、
 * 四个订单快捷」与健康相关的「体质自评卡、体质套组」原来看起来都像首页主内容，
 * 实际属于个人中心与健康专区，已整体移出——首页越短，功能越好找。
 *
 * 数据来源全部切真：
 * - Banner 为静态内容；快捷入口 key 跟随 home-config；套组为空时不制造搭配或合计价。
 * - 楼层标题与分类 id 来自 `GET /shop/product/home-config`，楼层商品走 `GET /shop/product?categoryId=`。
 * - 「猜你喜欢」走 `GET /shop/product/recommend`，加载更多退化为按页追加列表。
 * - 入驻品牌走 `GET /shop/shop`（v1.5 种子 1 家），跳转用数字主键。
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
import { useReveal } from '@/composables/useReveal';
import { useCartStore } from '@/stores/cart';
import type { HomeFloorVO, ProductCardVO, ShopVO } from '@/types/shop-api';

const cart = useCartStore();
useReveal();

/** 首层快捷词必须能在 `keyword` 模糊匹配（name + subtitle）下命中商品，否则会跳到空列表。 */
const floorKeywords = ['陈皮', '枸杞', '足浴', '灵芝', '血压'];

/* ---------- 楼层：标题 + 分类 id 由 home-config 下发 ---------- */
const floors = ref<HomeFloorVO[]>([]);
const floorProducts = ref<ProductCardVO[][]>([]);
const homeLoading = ref(true);
const homeError = ref('');
const entryKeys = ref<string[]>([]);
/** home-config 里也含体质自评/体征记录这类健康入口；首页只展示商城内的目的地。 */
const shownEntries = computed(() =>
  quickEntries.filter(
    (entry) => entryKeys.value.includes(entry.key) && entry.to.startsWith('/shop')
  )
);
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
    </section>

    <section v-if="shownEntries.length" class="entries card">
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
          <p>{{ idx === 1 ? '家用监测设备，读数需手工录入健康专区' : '商品信息与价格以服务端实时数据为准' }}</p>
        </div>
        <ul v-if="idx === 0" class="floor-keys">
          <li v-for="k in floorKeywords" :key="k">
            <RouterLink :to="`/shop/list?q=${k}`">{{ k }}</RouterLink>
          </li>
        </ul>
        <RouterLink
          :to="`/shop/list?cat=${floor.categoryIds[0]}`"
          class="floor-more"
        >
          查看全部 <Icon name="arrow-right" :size="14" />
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

        <article v-else class="note-card">
          <h3>家用监测怎么选</h3>
          <ol>
            <li><span class="step">1</span>先确认测量部位与量程</li>
            <li><span class="step">2</span>对照商品页规格与配件</li>
            <li><span class="step">3</span>读数自行记录，设备直连尚未开放</li>
          </ol>
          <p class="note-card-foot">设备自动同步与短信预警尚未开放；商品不作为医疗诊断依据。</p>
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
        <RouterLink to="/shop/list" class="floor-more">
          全部商品 <Icon name="arrow-right" :size="14" />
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

/* ---------- hero ----------
   两列：分类侧栏 + 轮播。原来的第三列放账户卡、订单快捷与体质自评卡，
   那些内容已归位到顶栏头像菜单与健康专区，首页不再重复一遍。 */
.hero {
  display: grid;
  grid-template-columns: 216px minmax(0, 1fr);
  gap: 14px;
  padding-top: 4px;
}

.hero-stage {
  min-width: 0;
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

.note-card {
  display: grid;
  align-content: start;
  gap: 12px;
  padding: 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface-2);

  h3 {
    font-size: 16px;
    font-weight: 700;
  }

  ol {
    display: grid;
    gap: 8px;
    color: var(--ink-2);
    font-size: 12.5px;
  }

  li {
    display: flex;
    align-items: center;
    gap: 9px;
  }

  .step {
    display: grid;
    place-items: center;
    flex: none;
    width: 20px;
    height: 20px;
    border-radius: var(--radius-pill);
    background: var(--brand-tint);
    color: var(--brand);
    font-size: 11px;
    font-weight: 700;
  }
}

.note-card-foot {
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid var(--line);
  color: var(--ink-3);
  font-size: 11.5px;
  line-height: 1.6;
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
  .entries {
    grid-template-columns: repeat(4, 1fr);
    row-gap: 6px;
  }

  .floor-body.two {
    grid-template-columns: repeat(2, 1fr);

    .note-card {
      grid-column: span 2;
    }
  }
}

@media (max-width: 860px) {
  .hero {
    grid-template-columns: minmax(0, 1fr);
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
  .floor-body.two .note-card {
    grid-column: span 2;
  }

  .feed-grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .entries {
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
