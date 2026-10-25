<script setup lang="ts">
/**
 * 商品详情（§4.2.3 `GET /shop/product/{id}`）。
 *
 * 三条硬规则：
 * 1. **价格与库存的唯一权威是 `skus[]`**，`skuGroups[].values[].priceDelta` 只供渲染。
 *    选中的规格组合按 `specPath` 拼成 `join('|')` 反查 SKU（后端保证 `specPath` 按组名升序）。
 * 2. 加购必须带**真实 `skuId`**，不能再像 mock 那样传商品对象。
 * 3. §8.2：`sections` → `detailBlocks[].paras`；评价正文在 v1.5 不提供（`8208`），
 *    只保留 `reviewTags` 印象词与好评率，评价列表页给「本期未开通」空态。
 *
 * 图片走 R12 本地映射（`imageFor`），`gallery[].fileId` 恒 `"0"`。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import type { ComponentPublicInstance } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { listProducts, productDetail } from '@/api/shop-api';
import { allCategories } from '@/api/catalog';
import { imageByAlt, imageFor } from '@/api/shop-assets';
import { errorMessage } from '@/api/http';
import { useReveal } from '@/composables/useReveal';
import { useFavorite } from '@/composables/useFavorite';
import { useCartStore } from '@/stores/cart';
import { useConfigStore } from '@/stores/config';
import { useUserStore } from '@/stores/user';
import { compactCount, num, yuan } from '@/utils/format';
import type { ProductCardVO, ProductDetailVO, ProductSkuVO } from '@/types/shop-api';

const route = useRoute();
const router = useRouter();
const cart = useCartStore();
const config = useConfigStore();
const user = useUserStore();

const id = computed(() => String(route.params.id ?? ''));
const detail = ref<ProductDetailVO | null>(null);
const loading = ref(true);
const error = ref('');
const ready = ref(false);

const favorite = useFavorite('product', () => id.value);

/* ---------- 加载 ---------- */
async function load() {
  loading.value = true;
  error.value = '';
  ready.value = false;
  detail.value = null;
  try {
    detail.value = await productDetail(id.value);
    initChoice();
    void loadSimilar();
    void favorite.refresh();
  } catch (e) {
    error.value = errorMessage(e);
  } finally {
    loading.value = false;
    boot();
  }
}

/* ---------- 首屏骨架：只为保留原有淡入节奏，不再假装异步 ---------- */
let bootTimer = 0;

function reduced() {
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

/* 内容在 ready 之后才挂载，useReveal 的 observer 只覆盖挂载时已存在的节点，
   这里补一次观察，保证后挂载的 .reveal 区块仍能淡入 */
let lateObserver: IntersectionObserver | null = null;

async function mountReveals() {
  await nextTick();
  const els = Array.from(document.querySelectorAll<HTMLElement>('.reveal:not(.is-in)'));
  if (!els.length) return;
  if (reduced()) {
    els.forEach((el) => el.classList.add('is-in'));
    return;
  }
  lateObserver?.disconnect();
  lateObserver = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (!entry.isIntersecting) return;
        entry.target.classList.add('is-in');
        lateObserver?.unobserve(entry.target);
      });
    },
    { rootMargin: '0px 0px -8% 0px', threshold: 0.12 }
  );
  els.forEach((el) => lateObserver?.observe(el));
}

function boot() {
  window.clearTimeout(bootTimer);
  if (reduced() || !detail.value) {
    ready.value = Boolean(detail.value);
    void mountReveals();
    return;
  }
  bootTimer = window.setTimeout(() => {
    ready.value = true;
    void mountReveals();
  }, 180);
}

useReveal();
onMounted(load);
onBeforeUnmount(() => {
  window.clearTimeout(bootTimer);
  lateObserver?.disconnect();
});

/* ---------- 图集：fileId 恒 "0"，按 imageAlt 映射本地素材 ---------- */
const shots = computed(() => {
  const d = detail.value;
  if (!d) return [] as { src: string; alt: string }[];
  const list = (d.gallery ?? [])
    .slice()
    .sort((a, b) => a.sortOrder - b.sortOrder)
    .map((g, i) => ({
      src: g.url || imageByAlt(g.alt) || d.mainImageUrl || imageFor(d.skuCode, g.alt),
      alt: g.alt || `${d.name} 第 ${i + 1} 张`,
    }));
  // 图集为空时至少给一张主图，避免 stage 空白
  return list.length ? list : [{ src: d.mainImageUrl || imageFor(d.skuCode, d.imageAlt), alt: d.imageAlt || d.name }];
});
const activeShot = ref(0);
const thumbEls: HTMLElement[] = [];

function setThumbEl(i: number, el: Element | ComponentPublicInstance | null) {
  if (el instanceof HTMLElement) thumbEls[i] = el;
}

function setShot(i: number, focus = false) {
  activeShot.value = Math.max(0, Math.min(i, shots.value.length - 1));
  if (focus) thumbEls[activeShot.value]?.focus();
}

function step(dir: number) {
  const n = shots.value.length;
  if (n < 2) return;
  setShot((activeShot.value + dir + n) % n, true);
}

function onShotKey(e: KeyboardEvent) {
  if (e.key === 'ArrowDown' || e.key === 'ArrowRight') {
    e.preventDefault();
    step(1);
  } else if (e.key === 'ArrowUp' || e.key === 'ArrowLeft') {
    e.preventDefault();
    step(-1);
  }
}

/* ---------- 规格选择：chosen 是每个组的 value 下标 ---------- */
const chosen = ref<number[]>([]);
const qty = ref(1);
const adding = ref(false);

function initChoice() {
  const d = detail.value;
  chosen.value = d
    ? (d.skuGroups ?? []).map((g) => {
        const hit = g.values.findIndex((v) => (v.stock ?? d.stock) > 0);
        return hit < 0 ? 0 : hit;
      })
    : [];
  qty.value = 1;
  activeShot.value = 0;
}

/** 选中组合 → `规格:250g 罐装|版本:标准版`（后端 `specPath` 已按组名升序，前端按同序拼）。 */
const specKey = computed(() => {
  const d = detail.value;
  if (!d) return '';
  const groups = d.skuGroups ?? [];
  if (!groups.length) return '';
  return groups
    .map((g, i) => {
      const value = g.values[chosen.value[i]];
      return value ? `${g.name}:${value.name}` : '';
    })
    .filter(Boolean)
    .join('|');
});

/** 选中的 SKU 行；无规格组时取最低价行（后端 `skus` 已按价格升序）。 */
const sku = computed<ProductSkuVO | null>(() => {
  const d = detail.value;
  if (!d?.skus?.length) return null;
  if (!specKey.value) return d.skus[0];
  return d.skus.find((s) => s.specPath.join('|') === specKey.value) ?? null;
});

const unitPrice = computed(() => num(sku.value?.price ?? detail.value?.price));
const marketPrice = computed(() => num(sku.value?.marketPrice ?? detail.value?.listPrice));
const saving = computed(() => Math.max(0, marketPrice.value - unitPrice.value));

const specs = computed(() => sku.value?.specText ?? '标准规格');
const stock = computed(() => sku.value?.stock ?? detail.value?.stock ?? 0);
/** 低库存阈值由服务端 `detail.lowStockThreshold` 下发（SYS_CONFIG）；不再 `?? 50` 兜底。 */
const lowStock = computed(() => stock.value < (detail.value?.lowStockThreshold ?? config.lowStockThreshold));
const soldOut = computed(() => stock.value === 0);
/** 包邮门槛同样来自 SYS_CONFIG，不在模板里写死 199（§8.2）。 */
const freeShippingText = computed(() =>
  config.loaded ? `满 ${config.freeShippingThreshold} 元包邮` : '满额包邮'
);

watch(stock, (s) => {
  qty.value = Math.max(1, Math.min(qty.value, s || 1));
});

function pick(group: number, value: number) {
  chosen.value = chosen.value.map((v, i) => (i === group ? value : v));
}

function bump(dir: number) {
  qty.value = Math.max(1, Math.min(qty.value + dir, stock.value || 1));
}

/** 某组某值的可售库存：有 SKU 行就用行上的，否则回落到组内声明的 */
function valueStock(gi: number, vi: number): number {
  const d = detail.value;
  const g = d?.skuGroups?.[gi];
  const declared = g?.values[vi]?.stock;
  if (declared !== null && declared !== undefined) return declared;
  return d?.stock ?? 0;
}

/* ---------- 同类推荐：同分类，走服务端 ----------
 * 详情 VO 只带 `categoryName` 不带 `categoryId`，所以先用分类树把名字翻回 id。
 */
const similar = ref<ProductCardVO[]>([]);
const categoryId = ref('');

async function resolveCategory() {
  const d = detail.value;
  if (!d?.categoryName) return;
  try {
    const tree = await allCategories();
    for (const root of tree) {
      if (root.name === d.categoryName) {
        categoryId.value = root.id;
        return;
      }
      const sub = (root.children ?? []).find((c) => c.name === d.categoryName);
      if (sub) {
        categoryId.value = sub.id;
        return;
      }
    }
  } catch {
    categoryId.value = '';
  }
}

async function loadSimilar() {
  const d = detail.value;
  if (!d) return;
  await resolveCategory();
  try {
    const page = await listProducts({
      categoryId: categoryId.value || undefined,
      page: 1,
      pageSize: 5,
    });
    similar.value = page.records.filter((p) => p.id !== d.id).slice(0, 4);
  } catch {
    similar.value = [];
  }
}

/* ---------- 下单动作 ---------- */
async function addToCart(): Promise<boolean> {
  const s = sku.value;
  if (!s) {
    cart.notify('该规格暂时无法购买');
    return false;
  }
  if (adding.value) return false;
  adding.value = true;
  try {
    const ok = await cart.add(s.id, qty.value);
    if (ok) cart.notify(`${detail.value?.name} 已加入购物车`);
    return ok;
  } finally {
    adding.value = false;
  }
}

async function buyNow() {
  if (await addToCart()) router.push('/checkout');
}

function contactService() {
  cart.notify('在线客服尚未开放，可先查看商品详情与帮助说明');
}

async function toggleFav() {
  if (!detail.value) return;
  if (!user.loggedIn) {
    await router.push({ path: '/login', query: { redirect: route.fullPath } });
    return;
  }
  if (await favorite.toggle()) {
    cart.notify(favorite.active.value ? '已加入收藏，可在个人中心查看' : '已取消收藏');
  } else if (favorite.error.value) {
    cart.notify(favorite.error.value);
  }
}

/* 换商品时整页复位 */
watch(id, () => {
  void load();
});
</script>

<template>
  <div class="container pd">
    <nav v-if="detail" class="crumbs" aria-label="面包屑">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink :to="`/shop/list?cat=${categoryId}`">{{ detail.categoryName }}</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span class="crumb-now" :title="detail.name">{{ detail.name }}</span>
    </nav>

    <!-- 骨架 -->
    <div v-if="!ready && !error" class="top" aria-busy="true">
      <div class="skel-gallery">
        <div class="skeleton skel-thumbs"></div>
        <div class="skeleton skel-stage"></div>
      </div>
      <div class="skel-panel">
        <div class="skeleton skel-line w70"></div>
        <div class="skeleton skel-line w40"></div>
        <div class="skeleton skel-line w55 h30"></div>
        <div class="skeleton skel-line w90"></div>
        <div class="skeleton skel-line w90"></div>
        <div class="skeleton skel-block"></div>
        <div class="skeleton skel-line w60"></div>
      </div>
    </div>

    <!-- 未找到 / 加载失败 -->
    <div v-else-if="!detail" class="empty pd-empty">
      <Icon name="warning-circle" :size="32" />
      <strong>{{ error || '商品不存在或已下架' }}</strong>
      <span v-if="error">请确认后端与网关已启动后重试。</span>
      <span v-else>该商品可能已下架，或链接中的 id 不对。</span>
      <div class="pd-empty-acts">
        <button v-if="error" class="btn primary sm" type="button" @click="load">重试</button>
        <RouterLink to="/shop/list" class="btn primary sm">去全部商品</RouterLink>
        <RouterLink to="/shop" class="btn ghost sm">回到首页</RouterLink>
      </div>
    </div>

    <template v-else>
      <!-- 顶部：图集 + 购买面板 -->
      <section class="top reveal">
        <div class="gallery">
          <figure class="stage">
            <img
              v-for="(s, i) in shots"
              :key="s.src + i"
              class="shot"
              :class="{ on: i === activeShot }"
              :src="s.src"
              :alt="s.alt"
            />
            <figcaption class="stage-cap">实拍 {{ activeShot + 1 }}/{{ shots.length }}</figcaption>
          </figure>
          <div class="thumbs" role="group" aria-label="商品实拍缩略图" @keydown="onShotKey">
            <button
              v-for="(s, i) in shots"
              :key="`t-${s.src}-${i}`"
              :ref="(el) => setThumbEl(i, el)"
              type="button"
              class="thumb"
              :class="{ on: i === activeShot }"
              :aria-current="i === activeShot ? 'true' : undefined"
              :aria-label="`第 ${i + 1} 张实拍`"
              @click="setShot(i)"
            >
              <img :src="s.src" :alt="s.alt" loading="lazy" />
            </button>
          </div>
        </div>

        <div class="panel">
          <header class="p-head">
            <h1>{{ detail.name }}</h1>
            <p class="p-sub">{{ detail.subtitle }}</p>
            <div class="p-tags">
              <span v-for="t in detail.tagNames" :key="t" class="tag">{{ t }}</span>
              <span class="tag tag-jade">{{ detail.brandName }}</span>
            </div>
          </header>

          <div class="p-price">
            <p class="pr-row">
              <span class="price num pr-main"><i class="sym">¥</i>{{ yuan(unitPrice) }}</span>
              <span v-if="marketPrice > unitPrice" class="price old num">¥{{ yuan(marketPrice) }}</span>
              <span v-if="saving > 0" class="chip save">省 ¥{{ yuan(saving) }}</span>
            </p>
            <p class="pr-meta">
              <span>已售 <b class="num">{{ compactCount(detail.soldCount) }}</b></span>
              <span class="dot"></span>
              <Icon name="star" :size="13" weight="fill" />
              <span class="num">{{ num(detail.rating).toFixed(1) }}</span>
              <span class="dot"></span>
              <span>好评 <b class="num">{{ detail.positiveRate }}%</b></span>
              <RouterLink :to="`/shop/product/${detail.id}/reviews`" class="rev-link">
                查看全部 {{ detail.reviewCount }} 条评价
                <Icon name="arrow-right" :size="12" />
              </RouterLink>
            </p>
          </div>

          <div v-if="detail.matching.length" class="match">
            <div class="match-head">
              <h2>体质匹配</h2>
              <RouterLink to="/health/assessment" class="match-again">
                <Icon name="scan" :size="13" /> 体质自评
              </RouterLink>
            </div>
            <ul class="match-rows">
              <li v-for="m in detail.matching" :key="m.constitution">
                <p class="mr-top">
                  <strong>{{ m.constitution }}</strong>
                  <span class="mr-line">{{ m.line }}</span>
                  <b class="num mr-score">{{ m.score }}</b>
                </p>
                <p class="bar"><i :style="{ width: `${m.score}%` }"></i></p>
              </li>
            </ul>
            <p class="match-note">此处为商品配置的体质适配信息，不是依据个人照片生成的匹配结果；仅作选购参考，不构成诊疗建议。</p>
          </div>

          <div v-if="detail.skuGroups.length" class="skus">
            <section v-for="(g, gi) in detail.skuGroups" :key="g.name" class="sku-group">
              <h3 class="sku-label">
                {{ g.name }}
                <em>{{ g.values[chosen[gi]]?.name ?? '未选' }}</em>
              </h3>
              <div class="sku-vals">
                <button
                  v-for="(v, vi) in g.values"
                  :key="v.name"
                  type="button"
                  class="sku-btn"
                  :class="{ on: chosen[gi] === vi }"
                  :disabled="valueStock(gi, vi) === 0"
                  :title="valueStock(gi, vi) === 0 ? '暂时缺货' : undefined"
                  @click="pick(gi, vi)"
                >
                  <span>{{ v.name }}</span>
                  <i v-if="num(v.priceDelta)" class="delta">
                    {{ num(v.priceDelta) > 0 ? '加' : '减' }} ¥{{ yuan(Math.abs(num(v.priceDelta))) }}
                  </i>
                  <i v-if="valueStock(gi, vi) === 0" class="oos">暂时缺货</i>
                </button>
              </div>
              <p v-if="g.hint" class="sku-hint">{{ g.hint }}</p>
            </section>
          </div>

          <div class="p-qty">
            <span class="pq-label">数量</span>
            <span class="stepper">
              <button type="button" class="st-btn" aria-label="减少一件" :disabled="qty <= 1" @click="bump(-1)">
                <Icon name="minus" :size="14" />
              </button>
              <span class="st-val num">{{ qty }}</span>
              <button type="button" class="st-btn" aria-label="增加一件" :disabled="qty >= stock" @click="bump(1)">
                <Icon name="plus" :size="14" />
              </button>
            </span>
            <span class="pq-stock">
              库存 <b class="num">{{ stock }}</b> 件
              <em v-if="lowStock && !soldOut" class="pq-low">仅剩 {{ stock }} 件</em>
              <em v-else-if="soldOut" class="pq-low">已售罄</em>
            </span>
          </div>

          <div class="p-ship">
            <span class="ps-main">
              <Icon name="map-pin" :size="14" />
              {{ detail.shop?.displayName ?? '海屋严选' }}
            </span>
            <span class="ps-chips">
              <span class="chip">{{ freeShippingText }}</span>
              <span class="chip">{{ detail.shipHours }} 小时内出库</span>
              <span v-if="detail.freeShipping" class="chip">单品包邮</span>
            </span>
          </div>

          <ul v-if="detail.services.length" class="svc-grid">
            <li v-for="s in detail.services" :key="s.title">
              <span class="svc-icon"><Icon :name="s.icon" :size="16" /></span>
              <span class="svc-txt">
                <strong>{{ s.title }}</strong>
                <em>{{ s.line }}</em>
              </span>
            </li>
          </ul>

          <div class="p-acts">
            <button class="btn primary lg" type="button" :disabled="adding || soldOut" @click="addToCart">
              <Icon name="cart" :size="17" />
              <span>{{ soldOut ? '已售罄' : adding ? '加入中…' : '加入购物车' }}</span>
            </button>
            <button class="btn trade lg" type="button" :disabled="soldOut" @click="buyNow">
              <span>立即购买</span>
            </button>
            <button
              class="icon-btn act-fav"
              type="button"
              :aria-pressed="favorite.active.value"
              :disabled="favorite.busy.value"
              :aria-label="favorite.active.value ? '取消收藏商品' : '收藏商品'"
              @click="toggleFav"
            >
              <Icon name="star" :size="17" :weight="favorite.active.value ? 'fill' : 'regular'" />
            </button>
            <button class="act-text" type="button" @click="contactService">
              <Icon name="chats-circle" :size="16" />
              <span>客服</span>
            </button>
          </div>

          <p class="assure-line">
            <Icon name="shield-check" :size="14" />
            商品信息与价格以服务端数据为准；售后与发票开具流程尚未开放
            <span class="al-sep"></span>
            <template v-if="user.loggedIn">积分 <b class="num">{{ user.points }}</b>，结算可抵扣</template>
            <template v-else><RouterLink to="/login">登录</RouterLink>后可用积分抵扣</template>
          </p>
        </div>
      </section>

      <!-- 商品亮点 -->
      <section v-if="detail.highlights.length" class="sec reveal">
        <header class="sec-head">
          <div>
            <h2>商品亮点</h2>
            <p>由{{ detail.brandName }}供货，商品信息以服务端数据为准</p>
          </div>
        </header>
        <ul class="hi-list">
          <li v-for="h in detail.highlights" :key="h.title" class="hi-row">
            <h3>{{ h.title }}</h3>
            <p>{{ h.body }}</p>
          </li>
        </ul>
      </section>

      <!-- 详情段落（§8.2：detailBlocks[].paras） -->
      <section v-if="detail.detailBlocks.length" class="sec reveal">
        <header class="sec-head">
          <div>
            <h2>详情段落</h2>
            <p>选购前请读完禁忌与存放说明</p>
          </div>
          <RouterLink :to="`/shop/brand/${detail.shopId}`" class="sec-link">
            进店看看 <Icon name="arrow-right" :size="13" />
          </RouterLink>
        </header>
        <div class="paras">
          <article v-for="s in detail.detailBlocks" :key="s.title" class="para">
            <h3>{{ s.title }}</h3>
            <p v-for="(p, i) in s.paras" :key="`${s.title}-${i}`">{{ p }}</p>
          </article>
        </div>
      </section>

      <!-- 规格参数 -->
      <section v-if="detail.attributes.length" class="sec reveal">
        <header class="sec-head">
          <div>
            <h2>规格参数</h2>
            <p>实际以商品包装与说明书为准</p>
          </div>
        </header>
        <dl class="attrs">
          <div v-for="a in detail.attributes" :key="a.label" class="attr">
            <dt>{{ a.label }}</dt>
            <dd>{{ a.value }}</dd>
          </div>
        </dl>
      </section>

      <!-- 评价摘要（v1.5 无评价正文，8208） -->
      <section class="sec reveal">
        <header class="sec-head">
          <div>
            <h2>评价摘要</h2>
            <p>共 {{ detail.reviewCount }} 条，本期只提供印象词与好评率</p>
          </div>
          <RouterLink :to="`/shop/product/${detail.id}/reviews`" class="sec-link">
            全部评价 <Icon name="arrow-right" :size="13" />
          </RouterLink>
        </header>

        <div class="rv-top">
          <p class="rv-rate">
            <b class="num">{{ detail.positiveRate }}</b>
            <span>% 好评</span>
          </p>
          <ul v-if="detail.reviewTags.length" class="rv-tags">
            <li v-for="t in detail.reviewTags" :key="t.name">
              <button
                type="button"
                class="rv-tag"
                :class="{ neg: t.sentiment === 'negative' }"
                @click="router.push(`/shop/product/${id}/reviews`)"
              >
                {{ t.name }} <span class="num">{{ t.count }}</span>
              </button>
            </li>
          </ul>
        </div>

        <p class="rv-empty-note">
          <Icon name="warning-circle" :size="14" />
          商品评价正文本期未开通（8208），暂不展示具体评价。
        </p>

        <RouterLink :to="`/shop/product/${detail.id}/reviews`" class="btn ghost">
          查看全部评价
          <Icon name="arrow-right" :size="15" />
        </RouterLink>
      </section>

      <!-- 同类推荐 -->
      <section v-if="similar.length" class="sec reveal">
        <header class="sec-head">
          <div>
            <h2>同类推荐</h2>
            <p>与「{{ detail.categoryName }}」同分类的其他在售商品</p>
          </div>
          <RouterLink :to="`/shop/list?cat=${categoryId}`" class="sec-link">
            更多同类 <Icon name="arrow-right" :size="13" />
          </RouterLink>
        </header>
        <div class="sim-grid">
          <ProductCard v-for="p in similar" :key="p.id" :product="p" />
        </div>
      </section>
    </template>

    <!-- 移动端吸底购买条 -->
    <div v-if="ready && detail && !soldOut" class="buybar">
      <div class="bb-in container">
        <p class="bb-price">
          <span class="price num"><i class="sym">¥</i>{{ yuan(unitPrice) }}</span>
          <span v-if="marketPrice > unitPrice" class="price old num">¥{{ yuan(marketPrice) }}</span>
        </p>
        <div class="bb-acts">
          <button class="btn primary sm" type="button" :disabled="adding" @click="addToCart">加入购物车</button>
          <button class="btn trade sm" type="button" @click="buyNow">立即购买</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.pd {
  display: grid;
  gap: 18px;
  padding-bottom: 24px;
}

/* ---------- crumbs ---------- */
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
    min-width: 0;
    max-width: 30ch;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    color: var(--ink-2);
  }
}

/* ---------- top block ---------- */
.top {
  display: grid;
  grid-template-columns: minmax(0, 46fr) minmax(0, 54fr);
  gap: 22px;
  align-items: start;
}

.gallery {
  display: grid;
  gap: 10px;
}

.stage {
  position: relative;
  overflow: hidden;
  aspect-ratio: 1 / 1;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface-3);

  .shot {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    object-fit: cover;
    opacity: 0;
    transition: opacity 0.3s var(--ease);

    &.on {
      opacity: 1;
    }
  }
}

.stage-cap {
  position: absolute;
  right: 10px;
  bottom: 10px;
  padding: 2px 9px;
  border-radius: var(--radius-pill);
  background: rgba(6, 18, 30, 0.72);
  color: var(--on-strong);
  font-size: 11px;
  letter-spacing: 0.02em;
}

.thumbs {
  display: flex;
  gap: 8px;
}

.thumb {
  flex: 1;
  padding: 0;
  overflow: hidden;
  border: 2px solid transparent;
  border-radius: var(--radius-sm);
  background: var(--surface-3);
  cursor: pointer;
  aspect-ratio: 1 / 1;
  transition: border-color 0.2s, transform 0.2s var(--ease);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }

  &:hover {
    transform: translateY(-2px);
  }

  &.on {
    border-color: var(--brand);
  }
}

@media (min-width: 1024px) {
  .gallery {
    grid-template-columns: 84px minmax(0, 1fr);
    align-items: start;
    position: sticky;
    top: 62px;
  }

  .stage {
    grid-column: 2;
  }

  .thumbs {
    grid-column: 1;
    flex-direction: column;
  }
}

/* ---------- purchase panel ---------- */
.panel {
  display: grid;
  gap: 16px;
  align-content: start;
  min-width: 0;
}

.p-head h1 {
  font-size: 25px;
  font-weight: 700;
  line-height: 1.32;
  letter-spacing: -0.01em;
}

.p-sub {
  margin-top: 5px;
  color: var(--ink-2);
  font-size: 13.5px;
}

.p-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  margin-top: 10px;
}

.p-price {
  padding: 14px 16px;
  border-radius: var(--radius-card);
  background: linear-gradient(180deg, var(--trade-tint), transparent 90%);
  border: 1px solid var(--line);
}

.pr-row {
  display: flex;
  align-items: baseline;
  gap: 9px;

  .pr-main {
    font-size: 34px;
  }

  .old {
    font-size: 14px;
  }

  .save {
    border-color: color-mix(in srgb, var(--trade) 26%, transparent);
    background: var(--surface);
    color: var(--trade);
    font-weight: 700;
  }
}

.pr-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  margin-top: 8px;
  color: var(--ink-3);
  font-size: 12.5px;

  b {
    color: var(--ink);
    font-weight: 700;
  }

  :deep(svg) {
    color: var(--brand);
  }

  .dot {
    width: 3px;
    height: 3px;
    border-radius: 50%;
    background: var(--line-2);
  }
}

.rev-link {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  margin-left: auto;
  color: var(--brand);
  font-weight: 600;

  &:hover {
    text-decoration: underline;
  }
}

/* ---------- 体质匹配 ---------- */
.match {
  padding: 14px 16px;
  border: 1px solid var(--brand-line);
  border-radius: var(--radius-card);
  background: var(--brand-tint);
}

.match-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;

  h2 {
    font-size: 15px;
    font-weight: 700;
  }
}

.match-again {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--brand);
  font-size: 12.5px;
  font-weight: 600;

  &:hover {
    text-decoration: underline;
  }
}

.match-rows {
  display: grid;
  gap: 10px;
}

.mr-top {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 13px;

  strong {
    font-weight: 700;
  }
}

.mr-line {
  flex: 1;
  min-width: 0;
  color: var(--ink-3);
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mr-score {
  color: var(--brand);
  font-weight: 700;
}

.bar {
  margin-top: 4px;
  height: 5px;
  border-radius: var(--radius-pill);
  background: color-mix(in srgb, var(--brand) 14%, transparent);
  overflow: hidden;

  i {
    display: block;
    height: 100%;
    border-radius: inherit;
    background: var(--brand);
    transition: width 0.5s var(--ease);
  }
}

.match-note {
  margin-top: 10px;
  color: var(--ink-3);
  font-size: 11.5px;
}

/* ---------- sku ---------- */
.skus {
  display: grid;
  gap: 14px;
}

.sku-label {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 7px;
  font-size: 13px;
  font-weight: 700;
  color: var(--ink-2);

  em {
    font-style: normal;
    font-weight: 400;
    color: var(--ink-3);
    font-size: 12px;
  }
}

.sku-vals {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.sku-btn {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  padding: 7px 15px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  background: var(--surface);
  font-size: 13px;
  cursor: pointer;
  transition: border-color 0.2s, color 0.2s, background 0.2s;

  &:hover:not(:disabled) {
    border-color: var(--brand-line);
  }

  &.on {
    border-color: var(--brand);
    background: var(--brand-tint);
    color: var(--brand);
    font-weight: 600;
  }

  &:disabled {
    opacity: 0.45;
    cursor: not-allowed;
    background: var(--surface-2);
    text-decoration: line-through;
  }

  .delta {
    font-style: normal;
    color: var(--trade);
    font-size: 11.5px;
    font-weight: 700;
  }

  .oos {
    font-style: normal;
    font-size: 11px;
    color: var(--ink-3);
    text-decoration: none;
  }
}

.sku-hint {
  margin-top: 6px;
  color: var(--ink-3);
  font-size: 11.5px;
}

/* ---------- qty / ship ---------- */
.p-qty {
  display: flex;
  align-items: center;
  gap: 12px;
}

.pq-label {
  color: var(--ink-2);
  font-size: 13px;
  font-weight: 600;
}

.stepper {
  display: inline-flex;
  align-items: center;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  overflow: hidden;
}

.st-btn {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border: 0;
  background: var(--surface-2);
  color: var(--ink-2);
  cursor: pointer;

  &:hover:not(:disabled) {
    background: var(--brand-tint);
    color: var(--brand);
  }

  &:disabled {
    opacity: 0.4;
    cursor: not-allowed;
  }
}

.st-val {
  min-width: 44px;
  text-align: center;
  font-weight: 700;
}

.pq-stock {
  color: var(--ink-3);
  font-size: 12.5px;

  .pq-low {
    margin-left: 6px;
    font-style: normal;
    color: var(--trade);
    font-weight: 700;
  }
}

.p-ship {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
  padding-top: 12px;
  border-top: 1px solid var(--line);

  .ps-main {
    display: inline-flex;
    align-items: center;
    gap: 5px;
    font-size: 13px;
    color: var(--ink-2);

    :deep(svg) {
      color: var(--brand);
    }
  }

  .ps-chips {
    display: inline-flex;
    gap: 6px;
  }

  .ps-act {
    display: inline-flex;
    align-items: center;
    gap: 8px;
    margin-left: auto;

    em {
      font-style: normal;
      color: var(--ink-3);
      font-size: 11.5px;
    }

    .btn:disabled {
      opacity: 0.5;
      cursor: not-allowed;
    }
  }
}

/* ---------- services ---------- */
.svc-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;

  li {
    display: grid;
    grid-template-columns: auto 1fr;
    gap: 10px;
    padding: 11px 12px;
    border: 1px solid var(--line);
    border-radius: var(--radius-md);
    background: var(--surface-2);
  }
}

.svc-icon {
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  border-radius: var(--radius-pill);
  background: var(--surface);
  border: 1px solid var(--brand-line);
  color: var(--brand);
}

.svc-txt {
  display: grid;
  min-width: 0;

  strong {
    font-size: 13px;
    font-weight: 700;
  }

  em {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
    line-height: 1.5;
  }
}

/* ---------- actions ---------- */
.p-acts {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-top: 4px;

  .btn {
    flex: 1;
  }

  .act-fav {
    flex: none;

    &.on {
      border-color: var(--trade);
      color: var(--trade);
      background: var(--trade-tint);
    }
  }

  .act-text {
    display: inline-flex;
    align-items: center;
    gap: 5px;
    flex: none;
    border: 0;
    background: none;
    color: var(--ink-2);
    font-size: 13px;
    cursor: pointer;

    :deep(svg) {
      color: var(--brand);
    }

    &:hover {
      color: var(--brand);
    }
  }
}

.assure-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  color: var(--ink-3);
  font-size: 11.5px;

  :deep(svg) {
    color: var(--brand);
  }

  b {
    color: var(--ink);
  }

  a {
    color: var(--brand);
  }

  .al-sep {
    width: 1px;
    height: 11px;
    background: var(--line-2);
  }
}

/* ---------- sections ---------- */
.sec {
  padding-top: 10px;
  border-top: 1px solid var(--line);

  h2 {
    font-size: 22px;
  }
}

.sec-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--ink-3);
  font-size: 12.5px;

  &:hover {
    color: var(--brand);
  }
}

.hi-list {
  display: grid;
}

.hi-row {
  display: grid;
  grid-template-columns: 148px minmax(0, 1fr);
  gap: 18px;
  padding: 14px 0;
  border-top: 1px solid var(--line);

  &:first-child {
    border-top: 0;
    padding-top: 4px;
  }

  h3 {
    font-size: 15px;
    font-weight: 700;
  }

  p {
    color: var(--ink-2);
    font-size: 13.5px;
    line-height: 1.75;
  }
}

.paras {
  display: grid;
  gap: 20px;
}

.para {
  max-width: 78ch;

  h3 {
    margin-bottom: 6px;
    font-size: 15.5px;
    font-weight: 700;

    &::before {
      content: '';
      display: inline-block;
      width: 4px;
      height: 15px;
      margin-right: 9px;
      border-radius: var(--radius-pill);
      background: var(--brand);
      vertical-align: -2px;
    }
  }

  p {
    color: var(--ink-2);
    font-size: 13.5px;
    line-height: 1.85;

    & + p {
      margin-top: 6px;
    }
  }
}

.attrs {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 34px;
}

.attr {
  display: grid;
  grid-template-columns: 118px minmax(0, 1fr);
  gap: 12px;
  padding: 11px 0;
  border-bottom: 1px dashed var(--line-2);

  dt {
    color: var(--ink-3);
    font-size: 12.5px;
  }

  dd {
    margin: 0;
    font-size: 13px;
    line-height: 1.6;
  }
}

/* ---------- reviews peek ---------- */
.rv-top {
  display: flex;
  align-items: center;
  gap: 20px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.rv-rate {
  display: flex;
  align-items: baseline;
  gap: 4px;
  color: var(--ink-3);
  font-size: 12.5px;

  b {
    font-size: 32px;
    font-weight: 700;
    color: var(--brand);
  }
}

.rv-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.rv-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 12px;
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  background: var(--surface-2);
  color: var(--ink-2);
  font-size: 12.5px;
  cursor: pointer;
  transition: border-color 0.2s, color 0.2s;

  .num {
    color: var(--ink-3);
  }

  &:hover {
    border-color: var(--brand-line);
    color: var(--brand);
  }

  &.neg {
    background: var(--trade-tint);
    color: var(--trade);

    .num {
      color: var(--trade);
    }
  }
}

.rv-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.rv-empty-note {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 16px;
  padding: 12px 14px;
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-md);
  background: var(--surface-2);
  color: var(--ink-3);
  font-size: 12.5px;

  :deep(svg) {
    color: var(--trade);
  }
}

.rv-item {
  display: grid;
  gap: 8px;
  padding: 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
}

.rv-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.rv-avatar {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  border-radius: var(--radius-pill);
  background: var(--brand-tint);
  border: 1px solid var(--brand-line);
  color: var(--brand);
  font-size: 13px;
  font-weight: 700;
}

.rv-who {
  display: grid;
  min-width: 0;
  flex: 1;

  strong {
    font-size: 13px;
  }

  em {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.rv-stars {
  display: inline-flex;
  gap: 2px;

  :deep(svg) {
    color: var(--brand);
  }
}

.rv-specs {
  color: var(--ink-3);
  font-size: 11.5px;
}

.rv-body {
  font-size: 13px;
  line-height: 1.75;
  color: var(--ink);
}

.rv-reply {
  padding: 9px 12px;
  border-left: 2px solid var(--brand);
  border-radius: 0 var(--radius-sm) var(--radius-sm) 0;
  background: var(--brand-tint);
  color: var(--ink-2);
  font-size: 12.5px;
  line-height: 1.65;

  strong {
    color: var(--brand);
  }
}

/* ---------- similar ---------- */
.sim-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  align-items: start;
}

/* ---------- skeleton ---------- */
.skel-gallery {
  display: grid;
  gap: 10px;
  grid-template-columns: 84px minmax(0, 1fr);
}

.skel-thumbs {
  border-radius: var(--radius-sm);
}

.skel-stage {
  aspect-ratio: 1 / 1;
}

.skel-panel {
  display: grid;
  gap: 12px;
  align-content: start;
}

.skel-line {
  height: 14px;
  border-radius: var(--radius-chip);

  &.h30 {
    height: 32px;
    border-radius: var(--radius-card);
  }
}

.skel-block {
  height: 132px;
  border-radius: var(--radius-card);
}

.w40 { width: 40%; }
.w55 { width: 55%; }
.w60 { width: 60%; }
.w70 { width: 72%; }
.w90 { width: 92%; }

/* ---------- empty ---------- */
.pd-empty {
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  background: var(--surface);

  :deep(svg) {
    color: var(--trade);
  }

  span {
    max-width: 34ch;
  }
}

.pd-empty-acts {
  display: flex;
  gap: 8px;
  margin-top: 4px;
}

/* ---------- sticky buy bar ---------- */
.buybar {
  display: none;
}

/* ---------- responsive ---------- */
@media (max-width: 1280px) {
  .top {
    gap: 18px;
  }

  .sim-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 960px) {
  .top {
    grid-template-columns: minmax(0, 1fr);
  }

  .gallery {
    position: static;
  }

  .rv-list,
  .attrs {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 640px) {
  .pd {
    gap: 14px;
    padding-bottom: 76px;
  }

  .crumbs .crumb-now {
    max-width: 14ch;
  }

  .pr-row .pr-main {
    font-size: 28px;
  }

  .hi-row {
    grid-template-columns: minmax(0, 1fr);
    gap: 4px;
  }

  .p-acts {
    flex-wrap: wrap;

    .btn {
      min-width: 44%;
    }
  }

  .svc-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .skel-gallery {
    grid-template-columns: minmax(0, 1fr);
  }

  .skel-thumbs {
    display: none;
  }

  .sim-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .buybar {
    display: block;
    position: fixed;
    inset: auto 0 0 0;
    z-index: 45;
    border-top: 1px solid var(--line);
    background: color-mix(in srgb, var(--surface) 94%, transparent);
    backdrop-filter: blur(8px);
    box-shadow: var(--shadow-md);
  }

  .bb-in {
    display: flex;
    align-items: center;
    gap: 12px;
    padding-block: 9px;
  }

  .bb-price {
    display: flex;
    align-items: baseline;
    gap: 6px;
    flex: 1;
    min-width: 0;

    .price:not(.old) {
      font-size: 20px;
    }

    .old {
      font-size: 11.5px;
    }
  }

  .bb-acts {
    display: flex;
    gap: 8px;
    flex: none;
  }
}

@media (max-width: 420px) {
  .sim-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .thumbs .thumb {
    flex: 0 0 72px;
  }
}
</style>
