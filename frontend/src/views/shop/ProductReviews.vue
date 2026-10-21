<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { productDetail, reviewsFor } from '@/api/shop';
import type { Review } from '@/types/shop';
import { useReveal } from '@/composables/useReveal';
import { yuan } from '@/utils/format';

const route = useRoute();
const id = computed(() => String(route.params.id ?? ''));
const detail = computed(() => productDetail(id.value));
const sample = computed<Review[]>(() => (detail.value ? reviewsFor(id.value) : []));

useReveal();

/* ---------- 星级分布 ---------- */
const dist = computed(() =>
  [5, 4, 3, 2, 1].map((star) => ({
    star,
    count: sample.value.filter((r) => r.rating === star).length,
  }))
);
const distTotal = computed(() => Math.max(1, sample.value.length));

function share(count: number) {
  return Math.round((count / distTotal.value) * 100);
}

/* ---------- 筛选与排序 ---------- */
type SortKey = 'default' | 'newest' | 'likes';

const activeTag = ref('');
const onlyMedia = ref(false);
const sort = ref<SortKey>('default');
const visibleSize = ref(6);

const sorts: { key: SortKey; label: string }[] = [
  { key: 'default', label: '默认' },
  { key: 'newest', label: '最新' },
  { key: 'likes', label: '点赞多' },
];

const likedIds = ref<string[]>([]);

function likeCount(r: Review) {
  return (r.likes ?? 0) + (likedIds.value.includes(r.id) ? 1 : 0);
}

function toggleLike(r: Review) {
  likedIds.value = likedIds.value.includes(r.id)
    ? likedIds.value.filter((x) => x !== r.id)
    : [...likedIds.value, r.id];
}

/** 演示数据只有 4 至 6 条，按轮次复制成更长的列表好演示分页 */
const pool = computed<Review[]>(() => {
  const src = sample.value;
  if (!src.length) return [];
  const out: Review[] = [];
  for (let round = 0; out.length < 18; round += 1) {
    src.forEach((r, i) => {
      out.push({
        ...r,
        id: round === 0 ? r.id : `${r.id}-x${round}`,
        likes: (r.likes ?? 0) + (round === 0 ? 0 : ((round * 6 + i * 3) % 14)),
      });
    });
  }
  return out;
});

const filtered = computed(() => {
  let list = pool.value;
  const tag = detail.value?.reviewTags.find((t) => t.name === activeTag.value);
  if (tag) {
    list = list.filter((r) => (tag.sentiment === 'neg' ? r.rating <= 3 : r.rating >= 4));
  }
  if (onlyMedia.value) list = list.filter((r) => (r.media?.length ?? 0) > 0);
  if (sort.value === 'newest') list = [...list].sort((a, b) => b.date.localeCompare(a.date));
  if (sort.value === 'likes') list = [...list].sort((a, b) => likeCount(b) - likeCount(a));
  return list;
});

const visible = computed(() => filtered.value.slice(0, visibleSize.value));
const ended = computed(() => visibleSize.value >= filtered.value.length);

function loadMore() {
  visibleSize.value = Math.min(visibleSize.value + 2, filtered.value.length);
}

function resetFilters() {
  activeTag.value = '';
  onlyMedia.value = false;
  sort.value = 'default';
  visibleSize.value = 6;
}

watch([activeTag, onlyMedia, sort], () => {
  visibleSize.value = 6;
});

watch(id, () => {
  likedIds.value = [];
  resetFilters();
});
</script>

<template>
  <div class="container rv-page">
    <nav v-if="detail" class="crumbs" aria-label="面包屑">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink :to="`/shop/list?cat=${detail.category}`">{{ detail.category }}</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink :to="`/shop/product/${id}`" class="crumb-now" :title="detail.name">
        {{ detail.name }}
      </RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>全部评价</span>
    </nav>

    <div v-if="!detail" class="empty rv-empty">
      <Icon name="warning-circle" :size="30" />
      <strong>商品不存在或已下架</strong>
      <span>找不到这个商品的评价数据。</span>
      <RouterLink to="/shop/list" class="btn primary sm">去全部商品</RouterLink>
    </div>

    <template v-else>
      <!-- 头部：商品 + 好评率 + 星级分布 -->
      <section class="rv-head card reveal">
        <RouterLink :to="`/shop/product/${id}`" class="rh-prod">
          <img :src="detail.image" :alt="detail.imageAlt" />
          <span class="rh-txt">
            <strong>{{ detail.name }}</strong>
            <em class="price num"><i class="sym">¥</i>{{ yuan(detail.price) }}</em>
            <i>已售 {{ detail.sold }} · 回到商品页看规格</i>
          </span>
        </RouterLink>

        <div class="rh-rate">
          <p class="rhr-num num">{{ detail.positiveRate }}<i>%</i></p>
          <p class="rhr-label">好评率</p>
          <p class="rhr-count">共 <b class="num">{{ detail.reviewCount }}</b> 条评价</p>
        </div>

        <ul class="rh-dist">
          <li v-for="d in dist" :key="d.star" class="dist-row">
            <span class="ds-label">
              <Icon name="star" :size="11" :weight="d.star >= 4 ? 'fill' : 'regular'" />
              <b class="num">{{ d.star }}</b>
            </span>
            <span class="ds-bar"><i :style="{ width: `${share(d.count)}%` }"></i></span>
            <span class="ds-num num">{{ d.count }}</span>
          </li>
          <li class="ds-foot">按最近 {{ sample.length }} 条评分明细统计</li>
        </ul>
      </section>

      <!-- 筛选条 -->
      <section class="rv-filters reveal">
        <div class="rf-tags">
          <button
            v-for="t in detail.reviewTags"
            :key="t.name"
            type="button"
            class="rf-tag"
            :class="{ neg: t.sentiment === 'neg', on: activeTag === t.name }"
            :aria-pressed="activeTag === t.name"
            @click="activeTag = activeTag === t.name ? '' : t.name"
          >
            {{ t.name }} <span class="num">{{ t.count }}</span>
          </button>
        </div>

        <div class="rf-right">
          <button
            type="button"
            class="rf-toggle"
            :class="{ on: onlyMedia }"
            :aria-pressed="onlyMedia"
            @click="onlyMedia = !onlyMedia"
          >
            <Icon name="image" :size="14" />
            <span>只看有图</span>
          </button>

          <div class="rf-sorts" role="group" aria-label="评价排序">
            <button
              v-for="s in sorts"
              :key="s.key"
              type="button"
              :class="{ on: sort === s.key }"
              @click="sort = s.key"
            >
              {{ s.label }}
            </button>
          </div>
        </div>
      </section>

      <!-- 评价列表 -->
      <section class="rv-list reveal">
        <p class="rv-count">
          当前条件命中 <b class="num">{{ filtered.length }}</b> 条
          <span v-if="activeTag">· 标签「{{ activeTag }}」</span>
        </p>

        <ul v-if="visible.length" class="rlist">
          <li v-for="r in visible" :key="r.id" class="ritem">
            <header class="ri-head">
              <span class="ri-avatar">{{ r.author.initials }}</span>
              <span class="ri-who">
                <strong>{{ r.author.name }}</strong>
                <em>
                  <span class="ri-chip">{{ r.author.tag }}</span>
                  <span class="num">{{ r.date }}</span>
                </em>
              </span>
              <span class="ri-stars" :aria-label="`${r.rating} 分`">
                <Icon
                  v-for="n in 5"
                  :key="n"
                  name="star"
                  :size="12"
                  :weight="n <= r.rating ? 'fill' : 'regular'"
                  :class="{ dim: n > r.rating }"
                />
              </span>
            </header>

            <p class="ri-specs">已选规格：{{ r.specs }}</p>
            <p class="ri-body">{{ r.content }}</p>

            <ul v-if="r.media?.length" class="ri-media">
              <li v-for="(m, i) in r.media" :key="`${r.id}-m-${i}`">
                <img :src="m.src" :alt="m.alt" loading="lazy" />
              </li>
            </ul>

            <div class="ri-foot">
              <button
                type="button"
                class="ri-like"
                :class="{ on: likedIds.includes(r.id) }"
                :aria-pressed="likedIds.includes(r.id)"
                @click="toggleLike(r)"
              >
                <Icon name="heartbeat" :size="14" />
                <span class="num">{{ likeCount(r) }}</span>
                <span>有用</span>
              </button>
              <RouterLink :to="`/shop/product/${id}`" class="ri-back">看商品</RouterLink>
            </div>

            <p v-if="r.reply" class="ri-reply">
              <strong>商家回复：</strong>{{ r.reply }}
            </p>
          </li>
        </ul>

        <div v-else class="empty rv-empty">
          <Icon name="magnifying-glass" :size="28" />
          <strong>没有符合条件的评价</strong>
          <span>换个标签，或者把「只看有图」关掉看看。</span>
          <button class="btn primary sm" type="button" @click="resetFilters">清空筛选</button>
        </div>

        <p v-if="filtered.length" class="rv-foot">
          <button v-if="!ended" class="btn ghost" type="button" @click="loadMore">加载更多</button>
          <span v-else>没有更多评价了</span>
        </p>
      </section>
    </template>
  </div>
</template>

<style scoped lang="scss">
.rv-page {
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
    flex: none;
  }

  .crumb-now {
    min-width: 0;
    max-width: 26ch;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

/* ---------- header ---------- */
.rv-head {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto minmax(240px, 340px);
  gap: 24px;
  align-items: center;
  padding: 18px 20px;
}

.rh-prod {
  display: grid;
  grid-template-columns: 92px minmax(0, 1fr);
  gap: 14px;
  min-width: 0;

  img {
    width: 92px;
    height: 92px;
    object-fit: cover;
    border: 1px solid var(--line);
    border-radius: var(--radius-md);
    background: var(--surface-3);
  }

  &:hover strong {
    color: var(--brand);
  }
}

.rh-txt {
  display: grid;
  gap: 5px;
  align-content: start;
  min-width: 0;

  strong {
    font-size: 15.5px;
    font-weight: 700;
    line-height: 1.45;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }

  .price {
    font-size: 17px;
  }

  i {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.rh-rate {
  padding-inline: 22px;
  border-left: 1px solid var(--line);
  border-right: 1px solid var(--line);
  text-align: center;

  .rhr-num {
    font-size: 40px;
    font-weight: 700;
    line-height: 1;
    color: var(--brand);
    letter-spacing: -0.02em;

    i {
      font-style: normal;
      font-size: 16px;
      margin-left: 2px;
    }
  }

  .rhr-label {
    margin-top: 4px;
    color: var(--ink-2);
    font-size: 12.5px;
    font-weight: 600;
  }

  .rhr-count {
    margin-top: 2px;
    color: var(--ink-3);
    font-size: 11.5px;

    b {
      color: var(--ink);
    }
  }
}

.rh-dist {
  display: grid;
  gap: 6px;
}

.dist-row {
  display: grid;
  grid-template-columns: 42px minmax(0, 1fr) 34px;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

.ds-label {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  color: var(--ink-3);

  :deep(svg) {
    color: var(--brand);
  }

  b {
    color: var(--ink-2);
    font-weight: 600;
  }
}

.ds-bar {
  height: 6px;
  border-radius: var(--radius-pill);
  background: var(--surface-3);
  overflow: hidden;

  i {
    display: block;
    height: 100%;
    min-width: 2px;
    border-radius: inherit;
    background: var(--brand);
    transition: width 0.45s var(--ease);
  }
}

.ds-num {
  text-align: right;
  color: var(--ink-2);
}

.ds-foot {
  margin-top: 2px;
  color: var(--ink-3);
  font-size: 11px;
  text-align: right;
}

/* ---------- filters ---------- */
.rv-filters {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding: 4px 0 12px;
  border-bottom: 1px solid var(--line);
}

.rf-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.rf-tag,
.rf-toggle {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 13px;
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  background: var(--surface-2);
  color: var(--ink-2);
  font-size: 12.5px;
  cursor: pointer;
  transition: border-color 0.2s, color 0.2s, background 0.2s;

  .num {
    color: var(--ink-3);
  }

  &:hover {
    border-color: var(--brand-line);
    color: var(--brand);
  }

  &.on {
    border-color: var(--brand);
    background: var(--brand-tint);
    color: var(--brand);
    font-weight: 600;
  }

  &.neg {
    background: var(--trade-tint);
    color: var(--trade);

    .num {
      color: var(--trade);
    }

    &.on {
      border-color: var(--trade);
      background: var(--trade-tint);
    }
  }
}

.rf-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.rf-toggle {
  :deep(svg) {
    color: currentColor;
  }
}

.rf-sorts {
  display: flex;
  padding: 3px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  background: var(--surface);

  button {
    padding: 4px 14px;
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

    &.on {
      background: var(--brand);
      color: var(--on-brand);
      font-weight: 600;
    }
  }
}

/* ---------- list ---------- */
.rv-count {
  margin-bottom: 12px;
  color: var(--ink-3);
  font-size: 12.5px;

  b {
    color: var(--ink);
  }
}

.rlist {
  display: grid;
  gap: 12px;
}

.ritem {
  display: grid;
  gap: 9px;
  padding: 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
}

.ri-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ri-avatar {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border-radius: var(--radius-pill);
  background: var(--brand-tint);
  border: 1px solid var(--brand-line);
  color: var(--brand);
  font-size: 13.5px;
  font-weight: 700;
}

.ri-who {
  display: grid;
  gap: 2px;
  flex: 1;
  min-width: 0;

  strong {
    font-size: 13.5px;
  }

  em {
    display: flex;
    align-items: center;
    gap: 8px;
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.ri-chip {
  padding: 1px 7px;
  border-radius: var(--radius-chip);
  background: var(--surface-2);
  color: var(--ink-2);
  font-size: 11px;
}

.ri-stars {
  display: inline-flex;
  gap: 2px;

  :deep(svg) {
    color: var(--brand);

    &.dim {
      color: var(--line-2);
    }
  }
}

.ri-specs {
  color: var(--ink-3);
  font-size: 11.5px;
}

.ri-body {
  font-size: 13.5px;
  line-height: 1.8;
  max-width: 84ch;
}

.ri-media {
  display: flex;
  gap: 8px;

  li {
    width: 64px;
    height: 64px;
    overflow: hidden;
    border: 1px solid var(--line);
    border-radius: var(--radius-sm);
    background: var(--surface-3);
  }

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.ri-foot {
  display: flex;
  align-items: center;
  gap: 14px;
  padding-top: 4px;
}

.ri-like {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 12px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  background: var(--surface-2);
  color: var(--ink-2);
  font-size: 12px;
  cursor: pointer;

  &:hover {
    border-color: var(--brand-line);
    color: var(--brand);
  }

  &.on {
    border-color: var(--brand);
    background: var(--brand-tint);
    color: var(--brand);
    font-weight: 600;
  }
}

.ri-back {
  color: var(--ink-3);
  font-size: 12px;

  &:hover {
    color: var(--brand);
  }
}

.ri-reply {
  margin-left: 14px;
  padding: 10px 13px;
  border-left: 2px solid var(--brand);
  background: var(--brand-tint);
  border-radius: 0 var(--radius-sm) var(--radius-sm) 0;
  color: var(--ink-2);
  font-size: 12.5px;
  line-height: 1.7;

  strong {
    color: var(--brand);
  }
}

.rv-foot {
  display: grid;
  place-items: center;
  gap: 6px;
  margin-top: 18px;
  color: var(--ink-3);
  font-size: 12.5px;

  .btn {
    min-width: 180px;
  }
}

/* ---------- empty ---------- */
.rv-empty {
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  background: var(--surface);

  span {
    max-width: 34ch;
  }
}

/* ---------- responsive ---------- */
@media (max-width: 1080px) {
  .rv-head {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .rh-dist {
    grid-column: span 2;
  }
}

@media (max-width: 720px) {
  .rv-head {
    grid-template-columns: minmax(0, 1fr);
    gap: 16px;
  }

  .rh-rate {
    padding-inline: 0;
    padding-block: 12px;
    border-left: 0;
    border-right: 0;
    border-top: 1px solid var(--line);
    border-bottom: 1px solid var(--line);
    text-align: left;
  }

  .rh-dist {
    grid-column: auto;
  }

  .rv-filters {
    align-items: flex-start;
  }

  .rf-right {
    width: 100%;
    justify-content: space-between;
  }
}

@media (max-width: 480px) {
  .ritem {
    padding: 14px;
  }

  .rh-prod {
    grid-template-columns: 74px minmax(0, 1fr);

    img {
      width: 74px;
      height: 74px;
    }
  }
}
</style>
