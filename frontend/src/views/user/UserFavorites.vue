<script setup lang="ts">
import { computed, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { favProductIds } from '@/api/favorites';
import { useCards } from '@/composables/useCards';
import { useCartStore } from '@/stores/cart';
import { useReveal } from '@/composables/useReveal';
import type { ProductCardVO } from '@/types/shop-api';

useReveal();

const cart = useCartStore();

// v1.5 无收藏表（§7 #2）：收藏 id 仍来自前端演示数据，卡片本身走后端真实商品
const baseIds = ref<string[]>([...favProductIds]);
const { cards: base } = useCards(baseIds);

const removed = ref<Record<string, boolean>>({});
const sort = ref<'recent' | 'price' | 'sale'>('recent');

const sorts = [
  { key: 'recent', label: '最近添加' },
  { key: 'price', label: '价格' },
  { key: 'sale', label: '销量' },
] as const;

const visible = computed(() => {
  const list = base.value.filter((p) => !removed.value[p.id]);
  if (sort.value === 'price') return [...list].sort((a, b) => Number(a.price) - Number(b.price));
  if (sort.value === 'sale') return [...list].sort((a, b) => b.soldCount - a.soldCount);
  return list;
});

function removeOne(p: ProductCardVO) {
  removed.value = { ...removed.value, [p.id]: true };
  cart.notify(`${p.name} 已移出收藏`);
}

async function addAll() {
  for (const p of visible.value) {
    const ok = await cart.add(p.skuId);
    if (ok) cart.notify(`${p.name} 已加入购物车`);
  }
}

function reset() {
  removed.value = {};
}
</script>

<template>
  <div class="fav">
    <div class="sec-head">
      <div>
        <h1>我的收藏</h1>
        <p>当前收藏 <b class="num">{{ visible.length }}</b> 件商品，共 {{ base.length }} 件。</p>
      </div>
      <button class="btn primary sm" type="button" :disabled="!visible.length" @click="addAll">
        <Icon name="cart-simple" :size="14" />一键加入购物车
      </button>
    </div>

    <div class="fav-bar">
      <div class="sorts" role="group" aria-label="收藏排序">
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
      <p class="hint"><Icon name="shield-check" :size="13" />收藏仅保存在本机演示状态</p>
    </div>

    <div v-if="visible.length" class="fav-grid">
      <div v-for="p in visible" :key="p.id" class="fav-cell">
        <ProductCard :product="p" compact />
        <button class="btn ghost sm block" type="button" @click="removeOne(p)">
          <Icon name="trash" :size="13" />移出收藏
        </button>
      </div>
    </div>

    <div v-else class="empty fav-empty">
      <Icon name="star" :size="30" />
      <strong>收藏夹是空的</strong>
      <span>去商城挑些好物，或先做一次舌诊看体质匹配。</span>
      <div class="e-acts">
        <RouterLink class="btn primary sm" to="/shop/list">去商城</RouterLink>
        <RouterLink class="btn ghost sm" to="/ai/tongue">拍舌象</RouterLink>
        <button v-if="base.length" class="btn ghost sm" type="button" @click="reset">恢复演示收藏</button>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.fav {
  display: grid;
  gap: 14px;
}

.sec-head {
  h1 {
    font-size: 22px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }

  p {
    margin-top: 4px;
    color: var(--ink-3);
    font-size: 13px;

    b {
      color: var(--ink);
      font-weight: 700;
    }
  }
}

.fav-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--line);
}

.sorts {
  display: flex;
  gap: 4px;

  button {
    padding: 5px 14px;
    border: 1px solid var(--line);
    border-radius: var(--radius-pill);
    background: var(--surface);
    color: var(--ink-2);
    font-size: 13px;
    cursor: pointer;

    &:hover {
      border-color: var(--brand-line);
      color: var(--brand);
    }

    &.on {
      background: var(--brand);
      border-color: var(--brand);
      color: var(--on-brand);
      font-weight: 600;
    }
  }
}

.hint {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--ink-3);
  font-size: 12.5px;

  :deep(svg) {
    color: var(--brand);
  }
}

.fav-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  align-items: start;
}

.fav-cell {
  display: grid;
  gap: 8px;

  .block {
    width: 100%;
    justify-content: center;
  }
}

.fav-empty {
  border: 1px dashed var(--line-2);
  border-radius: var(--radius-card);
  background: var(--surface);

  .e-acts {
    display: flex;
    gap: 10px;
    flex-wrap: wrap;
    justify-content: center;
  }
}

@media (max-width: 860px) {
  .fav-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 520px) {
  .fav-grid {
    grid-template-columns: 1fr;
  }
}
</style>
