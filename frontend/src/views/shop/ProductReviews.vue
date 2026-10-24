<script setup lang="ts">
/**
 * 全部评价（§4.2.3）。
 *
 * v1.5 **没有评价表**（§7 #3）：后端 `reviewTags` 仍下发（seed 里的标签与计数），但
 * 评价正文接口恒返回 `8208 评价功能未开通`。所以本页只保留「商品 + 好评率 + 标签」这三块
 * 真实数据，评价列表整块降级成空态，**不再有任何演示评价正文**——§8.2 要求删掉假的
 * `reviewCount = round(sold * 0.12)` 与伪造的评论条目。
 */
import { computed, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { productDetail } from '@/api/shop-api';
import { allCategories } from '@/api/catalog';
import { imageFor } from '@/api/shop-assets';
import { errorMessage } from '@/api/http';
import { useReveal } from '@/composables/useReveal';
import { num, yuan } from '@/utils/format';
import type { ProductDetailVO, ReviewTagVO } from '@/types/shop-api';

const route = useRoute();
const id = computed(() => String(route.params.id ?? ''));

const detail = ref<ProductDetailVO | null>(null);
const loading = ref(true);
const error = ref('');

async function load() {
  loading.value = true;
  error.value = '';
  detail.value = null;
  try {
    detail.value = await productDetail(id.value);
    void resolveCategory();
  } catch (e) {
    error.value = errorMessage(e);
  } finally {
    loading.value = false;
  }
}

watch(id, () => void load(), { immediate: true });

useReveal();

const image = computed(() =>
  detail.value ? imageFor(detail.value.skuCode, detail.value.imageAlt, detail.value.mainImageFileId) : ''
);

/**
 * `keyword` 只模糊 `name` + `subtitle`（§4.2.1），分类名搜不到商品。
 * 所以面包屑里的分类链接先用分类树把名字翻回 id，再按 `categoryId` 过滤。
 */
const categoryId = ref('');

async function resolveCategory() {
  const name = detail.value?.categoryName;
  if (!name) return;
  try {
    const tree = await allCategories();
    for (const root of tree) {
      if (root.name === name) {
        categoryId.value = root.id;
        return;
      }
      const sub = (root.children ?? []).find((child) => child.name === name);
      if (sub) {
        categoryId.value = sub.id;
        return;
      }
    }
  } catch {
    categoryId.value = '';
  }
}

const categoryLink = computed(() => (categoryId.value ? `/shop/list?cat=${categoryId.value}` : '/shop/list'));

watch(id, () => void resolveCategory(), { immediate: true });

/* ---------- 标签（真实数据；`sentiment` 已改为 positive/neutral/negative） ---------- */
const activeTag = ref('');
const tags = computed<ReviewTagVO[]>(() => detail.value?.reviewTags ?? []);
const activeSentiment = computed(
  () => tags.value.find((t) => t.name === activeTag.value)?.sentiment ?? null
);

function toggleTag(name: string) {
  activeTag.value = activeTag.value === name ? '' : name;
}

watch(id, () => {
  activeTag.value = '';
  categoryId.value = '';
});
</script>

<template>
  <div class="container rv-page">
    <nav v-if="detail" class="crumbs" aria-label="面包屑">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink :to="categoryLink">
        {{ detail.categoryName }}
      </RouterLink>
      <Icon name="caret-right" :size="12" />
      <RouterLink :to="`/shop/product/${id}`" class="crumb-now" :title="detail.name">
        {{ detail.name }}
      </RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>全部评价</span>
    </nav>

    <div v-if="error" class="empty rv-empty">
      <Icon name="warning-circle" :size="30" />
      <strong>商品不存在或已下架</strong>
      <span>{{ error }}</span>
      <RouterLink to="/shop/list" class="btn primary sm">去全部商品</RouterLink>
    </div>

    <div v-else-if="loading" class="empty rv-empty" aria-busy="true">
      <Icon name="arrows-clockwise" :size="26" />
      <span>正在加载商品…</span>
    </div>

    <template v-else-if="detail">
      <!-- 头部：商品 + 好评率 + 评价规模 -->
      <section class="rv-head card reveal">
        <RouterLink :to="`/shop/product/${id}`" class="rh-prod">
          <img :src="image" :alt="detail.imageAlt || detail.name" />
          <span class="rh-txt">
            <strong>{{ detail.name }}</strong>
            <em class="price num"><i class="sym">¥</i>{{ yuan(detail.price) }}</em>
            <i>已售 {{ detail.soldCount }} · 回到商品页看规格</i>
          </span>
        </RouterLink>

        <div class="rh-rate">
          <p class="rhr-num num">{{ num(detail.positiveRate).toFixed(1) }}<i>%</i></p>
          <p class="rhr-label">好评率</p>
          <p class="rhr-count">共 <b class="num">{{ detail.reviewCount }}</b> 条评价</p>
        </div>

        <div class="rh-note">
          <p>评分 <b class="num">{{ num(detail.rating).toFixed(1) }}</b> / 5.0</p>
          <p class="rn-line">星级分布与评价正文本期未开通（8208），只展示后端下发的汇总指标。</p>
        </div>
      </section>

      <!-- 标签（真实数据） -->
      <section v-if="tags.length" class="rv-filters reveal">
        <div class="rf-tags">
          <button
            v-for="t in tags"
            :key="t.name"
            type="button"
            class="rf-tag"
            :class="{ neg: t.sentiment === 'negative', on: activeTag === t.name }"
            :aria-pressed="activeTag === t.name"
            @click="toggleTag(t.name)"
          >
            {{ t.name }} <span class="num">{{ t.count }}</span>
          </button>
        </div>
      </section>

      <!-- 评价列表：整块降级 -->
      <section class="rv-list reveal">
        <div class="empty rv-empty">
          <Icon name="chats-circle" :size="28" />
          <strong>评价正文本期未开通</strong>
          <span>
            v1.5 没有评价表（§7 #3），后端返回 8208。上面的标签与好评率是后端下发的真实汇总数据。
            <template v-if="activeTag">
              已选标签「{{ activeTag }}」（{{ activeSentiment === 'negative' ? '负面' : '正面' }}）。
            </template>
          </span>
          <div class="re-acts">
            <RouterLink :to="`/shop/product/${id}`" class="btn primary sm">回商品页</RouterLink>
            <button v-if="activeTag" class="btn ghost sm" type="button" @click="activeTag = ''">
              清空标签
            </button>
          </div>
        </div>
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

.rh-note {
  display: grid;
  gap: 4px;
  padding-inline: 4px;
  color: var(--ink-2);
  font-size: 12.5px;

  b {
    color: var(--ink);
    font-weight: 700;
  }

  .rn-line {
    color: var(--ink-3);
    font-size: 11.5px;
    line-height: 1.6;
  }
}

/* ---------- filters（标签来自后端 `reviewTags`，不做本地筛选） ---------- */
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

.rf-tag {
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

/* ---------- empty ---------- */
.re-acts {
  display: flex;
  gap: 8px;
  margin-top: 4px;
}

.rv-empty {
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  background: var(--surface);

  span {
    max-width: 46ch;
  }
}

/* ---------- responsive ---------- */
@media (max-width: 1080px) {
  .rv-head {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .rh-note {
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

  .rh-note {
    grid-column: auto;
  }

  .rv-filters {
    align-items: flex-start;
  }
}

@media (max-width: 480px) {
  .rh-prod {
    grid-template-columns: 74px minmax(0, 1fr);

    img {
      width: 74px;
      height: 74px;
    }
  }
}
</style>
