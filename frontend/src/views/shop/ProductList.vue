<script setup lang="ts">
/**
 * 商品列表（§4.2.1 `GET /shop/product`）。
 *
 * §8.2 / R7：筛选与排序**全部交给服务端**，前端不再有 `allListings` 本地过滤。
 * 后端只接受 `categoryId / shopId / keyword / sortBy / page / pageSize`：
 * - 没有价格区间参数，所以价格筛选整块删除（保留输入框会给出「筛了但没生效」的假象）。
 * - `keyword` 只模糊 `name` + `subtitle`（§4.2.1），所以「体质标签」那组按钮也删除，
 *   它原来塞的是 `气虚质` 这类词，后端匹配不到任何商品。
 */
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { listProducts, type ProductQuery } from '@/api/shop-api';
import { allCategories, cachedCategories } from '@/api/catalog';
import { errorMessage } from '@/api/http';
import type { CategoryNodeVO, ProductCardVO } from '@/types/shop-api';

const route = useRoute();
const router = useRouter();

/** UI 排序键 → 后端白名单（`ShopConfigSupport.PRODUCT_SORTS`）。 */
const SORT_MAP = {
  mix: 'composite',
  sale: 'sales',
  priceUp: 'priceAsc',
  priceDown: 'priceDesc',
  newest: 'newest',
} as const;

const sorts = [
  { key: 'mix', label: '综合' },
  { key: 'sale', label: '销量' },
  { key: 'priceUp', label: '价格从低到高' },
  { key: 'priceDown', label: '价格从高到低' },
  { key: 'newest', label: '上新' },
] as const;

type SortKey = keyof typeof SORT_MAP;

const keyword = ref((route.query.q as string) || '');
const searchInput = ref(keyword.value);
/** 一二级都可：有二级时用二级（更精确），否则用一级 */
const catId = ref((route.query.sub as string) || (route.query.cat as string) || '');
/** 店铺页「全部商品」带过来的 `shopId`（§4.2.1 支持） */
const shopId = ref((route.query.shopId as string) || '');
const sort = ref<SortKey>('mix');
const page = ref(1);
const PAGE_SIZE = 20;

const records = ref<ProductCardVO[]>([]);
const total = ref(0);
const loading = ref(false);
const error = ref('');
/** 并发保护：只有最后一次发起的请求能落结果，避免快速切分类时的乱序覆盖。 */
let seq = 0;

const tree = ref<CategoryNodeVO[]>([]);
const roots = computed(() => tree.value.filter((c) => c.level === 1 && c.name !== '其他'));

const activeCat = computed(() => {
  if (!catId.value) return null;
  for (const r of tree.value) {
    if (r.id === catId.value) return r;
    const sub = (r.children ?? []).find((c) => c.id === catId.value);
    if (sub) return sub;
  }
  return null;
});

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)));

async function loadTree() {
  try {
    tree.value = await allCategories();
  } catch {
    tree.value = cachedCategories();
  }
}

async function load() {
  const mine = ++seq;
  loading.value = true;
  error.value = '';
  const query: ProductQuery = {
    page: page.value,
    pageSize: PAGE_SIZE,
    sortBy: SORT_MAP[sort.value],
  };
  if (catId.value) query.categoryId = catId.value;
  if (shopId.value) query.shopId = shopId.value;
  if (keyword.value.trim()) query.keyword = keyword.value.trim();
  try {
    const result = await listProducts(query);
    if (mine !== seq) return;
    records.value = result.records;
    total.value = result.total;
  } catch (e) {
    if (mine !== seq) return;
    error.value = errorMessage(e);
    records.value = [];
    total.value = 0;
  } finally {
    if (mine === seq) loading.value = false;
  }
}

/** 路由变化（分类栏点击、顶部搜索）时同步本地筛选态并重拉。 */
watch(
  () => route.fullPath,
  () => {
    if (route.name !== 'shop-list') return;
    keyword.value = (route.query.q as string) || '';
    searchInput.value = keyword.value;
    catId.value = (route.query.sub as string) || (route.query.cat as string) || '';
    shopId.value = (route.query.shopId as string) || '';
    page.value = 1;
    void load();
  },
  { immediate: true }
);

void loadTree();

function setSort(key: SortKey) {
  sort.value = key;
  page.value = 1;
  void load();
}

function pickCat(id: string) {
  catId.value = catId.value === id ? '' : id;
  page.value = 1;
  // 分类写回路由，刷新/回退都能还原
  void router.replace({ query: { ...route.query, cat: catId.value || undefined, sub: undefined } });
  void load();
}

function submitSearch() {
  keyword.value = searchInput.value;
  page.value = 1;
  void router.replace({ query: { ...route.query, q: keyword.value.trim() || undefined } });
  void load();
}

function reset() {
  searchInput.value = '';
  keyword.value = '';
  catId.value = '';
  shopId.value = '';
  sort.value = 'mix';
  page.value = 1;
  void router.replace({ query: {} });
  void load();
}

function goPage(p: number) {
  const next = Math.min(totalPages.value, Math.max(1, p));
  if (next === page.value) return;
  page.value = next;
  void load();
}
</script>

<template>
  <div class="container list-page">
    <nav class="crumbs">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>{{ activeCat?.name || (keyword ? `“${keyword}” 的搜索结果` : shopId ? '店内商品' : '全部商品') }}</span>
    </nav>

    <div class="list-body">
      <aside class="filters card">
        <section>
          <h3>分类</h3>
          <ul class="check-list">
            <li v-for="c in roots" :key="c.id">
              <button
                type="button"
                :class="{ on: catId === c.id }"
                @click="pickCat(c.id)"
              >
                <Icon :name="catId === c.id ? 'check-circle' : (c.icon || 'seal-check')" :size="14" />
                <span>{{ c.name }}</span>
                <em class="num">{{ c.productCount }}</em>
              </button>
            </li>
          </ul>
          <p v-if="!roots.length" class="filters-hint">分类加载中…</p>
        </section>

        <section v-if="activeCat?.children?.length">
          <h3>{{ activeCat.name }} · 二级</h3>
          <ul class="check-list">
            <li v-for="s in activeCat.children" :key="s.id">
              <button type="button" :class="{ on: catId === s.id }" @click="pickCat(s.id)">
                <Icon :name="catId === s.id ? 'check-circle' : 'caret-right'" :size="14" />
                <span>{{ s.name }}</span>
                <em class="num">{{ s.productCount }}</em>
              </button>
            </li>
          </ul>
        </section>

        <button class="btn ghost sm block" type="button" @click="reset">清空筛选</button>
      </aside>

      <div class="results">
        <div class="toolbar">
          <div class="sorts">
            <button
              v-for="s in sorts"
              :key="s.key"
              type="button"
              :class="{ on: sort === s.key }"
              @click="setSort(s.key)"
            >
              {{ s.label }}
            </button>
          </div>
          <form class="search" role="search" @submit.prevent="submitSearch">
            <input
              v-model="searchInput"
              type="search"
              maxlength="50"
              placeholder="搜商品名或卖点"
              aria-label="搜索商品"
            />
            <button class="btn primary sm" type="submit">
              <Icon name="magnifying-glass" :size="14" />
            </button>
          </form>
        </div>

        <p class="count">
          共 <b class="num">{{ total }}</b> 件商品<span v-if="totalPages > 1">，第 {{ page }}/{{ totalPages }} 页</span>
        </p>

        <p v-if="error" class="load-error" role="alert">
          <Icon name="warning-circle" :size="14" />{{ error }}
          <button class="lnk" type="button" @click="load">重试</button>
        </p>

        <div v-if="records.length" class="grid" :aria-busy="loading">
          <ProductCard v-for="p in records" :key="p.id" :product="p" />
        </div>

        <div v-else-if="!loading && !error" class="empty state-empty">
          <Icon name="magnifying-glass" :size="30" />
          <strong>没有符合条件的商品</strong>
          <span>换个分类或关键词试试；商品库只上架 `status=on_sale` 的行。</span>
          <button class="btn primary sm" type="button" @click="reset">清空筛选条件</button>
        </div>

        <div v-else-if="loading" class="empty state-empty">
          <Icon name="arrows-clockwise" :size="26" />
          <span>正在加载商品…</span>
        </div>

        <nav v-if="totalPages > 1" class="pager" aria-label="分页">
          <button class="btn ghost sm" type="button" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
          <button
            v-for="p in totalPages"
            :key="p"
            class="pg"
            type="button"
            :class="{ on: p === page }"
            :aria-current="p === page ? 'page' : undefined"
            @click="goPage(p)"
          >
            {{ p }}
          </button>
          <button class="btn ghost sm" type="button" :disabled="page >= totalPages" @click="goPage(page + 1)">
            下一页
          </button>
        </nav>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.list-page {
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

.list-body {
  display: grid;
  grid-template-columns: 232px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.filters {
  position: sticky;
  top: 62px;
  display: grid;
  gap: 16px;
  padding: 16px;
  row-gap: 18px;

  h3 {
    margin-bottom: 8px;
    font-size: 13px;
    font-weight: 700;
    color: var(--ink-2);
  }
}

.filters-hint {
  color: var(--ink-3);
  font-size: 12px;
}

.check-list {
  display: grid;
  gap: 2px;

  button {
    display: flex;
    align-items: center;
    gap: 8px;
    width: 100%;
    padding: 6px 8px;
    border: 0;
    border-radius: var(--radius-sm);
    background: none;
    color: var(--ink-2);
    font-size: 13px;
    text-align: left;
    cursor: pointer;

    :deep(svg) {
      color: var(--line-2);
    }

    em {
      margin-left: auto;
      color: var(--ink-3);
      font-size: 11.5px;
      font-style: normal;
    }

    &:hover {
      background: var(--surface-2);
    }

    &.on {
      color: var(--brand);
      font-weight: 600;
      background: var(--brand-tint);

      :deep(svg) {
        color: var(--brand);
      }
    }
  }
}

.btn.block {
  width: 100%;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding: 0 4px 10px;
  border-bottom: 1px solid var(--line);
  margin-bottom: 10px;
}

.sorts {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;

  button {
    padding: 5px 12px;
    border: 1px solid transparent;
    border-radius: var(--radius-pill);
    background: none;
    color: var(--ink-2);
    font-size: 13px;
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

.search {
  display: flex;
  gap: 6px;

  input {
    width: 190px;
    height: 32px;
    padding: 0 10px;
    border: 1px solid var(--line-2);
    border-radius: var(--radius-sm);
    background: var(--surface);
    font-size: 13px;

    &:focus-visible {
      border-color: var(--brand);
    }
  }
}

.count {
  color: var(--ink-3);
  font-size: 12.5px;
  margin-bottom: 12px;

  b {
    color: var(--ink);
    font-weight: 700;
  }
}

.load-error {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 12px;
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

.grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  align-items: start;

  &[aria-busy='true'] {
    opacity: 0.55;
  }
}

.state-empty {
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  background: var(--surface);

  :deep(svg) {
    color: var(--ink-3);
  }

  span {
    max-width: 38ch;
  }
}

.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  margin-top: 20px;

  .pg {
    min-width: 32px;
    height: 32px;
    padding: 0 8px;
    border: 1px solid var(--line);
    border-radius: var(--radius-sm);
    background: var(--surface);
    color: var(--ink-2);
    font-size: 13px;
    cursor: pointer;

    &.on {
      border-color: var(--brand);
      background: var(--brand);
      color: var(--on-brand);
      font-weight: 600;
    }
  }
}

@media (max-width: 1080px) {
  .grid {
    grid-template-columns: repeat(3, 1fr);
  }
}

@media (max-width: 860px) {
  .list-body {
    grid-template-columns: 1fr;
  }

  .filters {
    position: static;
    grid-template-columns: repeat(2, 1fr);
    align-items: start;

    .btn.block {
      grid-column: span 2;
    }
  }
}

@media (max-width: 640px) {
  .grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .toolbar {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
  }

  .search input {
    width: 100%;
  }
}

@media (max-width: 420px) {
  .grid {
    grid-template-columns: 1fr;
  }

  .filters {
    grid-template-columns: 1fr;
  }
}
</style>
