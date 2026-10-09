<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { allListings } from '@/api/shop';
import { compactCount } from '@/utils/format';

const route = useRoute();
const query = ref<string>((route.query.q as string) || (route.query.sub as string) || '');
const activeCat = ref<string>((route.query.cat as string) || '');
const minPrice = ref('');
const maxPrice = ref('');
const sort = ref<'mix' | 'sale' | 'priceUp' | 'priceDown'>('mix');

watch(
  () => route.fullPath,
  () => {
    query.value = (route.query.q as string) || (route.query.sub as string) || '';
    activeCat.value = (route.query.cat as string) || '';
  }
);

const cats = ['养生茶饮', '药食同源', '艾灸理疗', '滋补膏粉', '智能监测'];

const pool = computed(() => allListings);

const filtered = computed(() => {
  const lo = Number(minPrice.value) || 0;
  const hi = Number(maxPrice.value) || Infinity;
  const list = pool.value.filter((p) => {
    if (activeCat.value && p.category !== activeCat.value) return false;
    if (p.price < lo || p.price > hi) return false;
    if (query.value) {
      const needle = query.value.trim();
      const hay = `${p.name}${p.subtitle}${p.category}${p.brand}${p.tags.join('')}`;
      if (needle && !hay.includes(needle)) return false;
    }
    return true;
  });
  if (sort.value === 'sale') return list.sort((a, b) => b.sold - a.sold);
  if (sort.value === 'priceUp') return list.sort((a, b) => a.price - b.price);
  if (sort.value === 'priceDown') return list.sort((a, b) => b.price - a.price);
  return list;
});

const sorts = [
  { key: 'mix', label: '综合' },
  { key: 'sale', label: '销量' },
  { key: 'priceUp', label: '价格从低到高' },
  { key: 'priceDown', label: '价格从高到低' },
] as const;

function reset() {
  query.value = '';
  activeCat.value = '';
  minPrice.value = '';
  maxPrice.value = '';
  sort.value = 'mix';
}
</script>

<template>
  <div class="container list-page">
    <nav class="crumbs">
      <RouterLink to="/shop">商城首页</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>{{ activeCat || (query ? `“${query}” 的搜索结果` : '全部商品') }}</span>
    </nav>

    <div class="list-body">
      <aside class="filters card">
        <section>
          <h3>分类</h3>
          <ul class="check-list">
            <li v-for="c in cats" :key="c">
              <button type="button" :class="{ on: activeCat === c }" @click="activeCat = activeCat === c ? '' : c">
                <Icon :name="activeCat === c ? 'check-circle' : 'seal-check'" :size="14" />
                <span>{{ c }}</span>
              </button>
            </li>
          </ul>
        </section>

        <section>
          <h3>价格</h3>
          <div class="price-range">
            <input v-model="minPrice" type="number" min="0" placeholder="最低价" aria-label="最低价" />
            <span>至</span>
            <input v-model="maxPrice" type="number" min="0" placeholder="最高价" aria-label="最高价" />
          </div>
          <p class="range-help">仅支持整数区间</p>
        </section>

        <section>
          <h3>体质标签</h3>
          <div class="tag-cloud">
            <button v-for="t in ['气虚质', '痰湿质', '阳虚质', '睡眠浅', '血压偏高']" :key="t" type="button" @click="query = t">
              {{ t }}
            </button>
          </div>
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
              @click="sort = s.key"
            >
              {{ s.label }}
            </button>
          </div>
          <p class="count">
            共 <b class="num">{{ filtered.length }}</b> 件商品
            <span v-if="filtered.length">，月销合计约 {{ compactCount(filtered.reduce((s, p) => s + p.sold, 0)) }}件</span>
          </p>
        </div>

        <div v-if="filtered.length" class="grid">
          <ProductCard v-for="p in filtered" :key="p.id" :product="p" />
        </div>

        <div v-else class="empty state-empty">
          <Icon name="magnifying-glass" :size="30" />
          <strong>没有符合条件的商品</strong>
          <span>示例数据只有 {{ allListings.length }} 个 SKU，试试放宽价格或换个体质标签。</span>
          <button class="btn primary sm" type="button" @click="reset">清空筛选条件</button>
        </div>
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

.price-range {
  display: flex;
  align-items: center;
  gap: 6px;

  input {
    width: 100%;
    height: 32px;
    padding: 0 8px;
    border: 1px solid var(--line-2);
    border-radius: var(--radius-sm);
    background: var(--surface);
    font-size: 13px;

    &::placeholder {
      color: var(--ink-3);
    }

    &:focus-visible {
      border-color: var(--brand);
    }
  }

  span {
    color: var(--ink-3);
    font-size: 12px;
    flex: none;
  }
}

.range-help {
  margin-top: 5px;
  color: var(--ink-3);
  font-size: 11px;
}

.tag-cloud {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;

  button {
    padding: 4px 10px;
    border: 1px solid var(--line);
    border-radius: var(--radius-pill);
    background: var(--surface-2);
    color: var(--ink-2);
    font-size: 12px;
    cursor: pointer;

    &:hover {
      border-color: var(--brand);
      color: var(--brand);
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
  padding: 0 4px 10px;
  border-bottom: 1px solid var(--line);
  margin-bottom: 14px;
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

.count {
  color: var(--ink-3);
  font-size: 12.5px;
  white-space: nowrap;

  b {
    color: var(--ink);
    font-weight: 700;
  }
}

.grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  align-items: start;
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
    align-items: flex-start;
    gap: 8px;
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
