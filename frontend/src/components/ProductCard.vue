<script setup lang="ts">
import { computed, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import { imageFor } from '@/api/shop-assets';
import { useCartStore } from '@/stores/cart';
import { compactCount, num, yuan } from '@/utils/format';
import type { ProductCardVO } from '@/types/shop-api';
import { setFavorite } from '@/api/community';
import { errorMessage } from '@/api/http';

/**
 * 商品卡片（API接口文档.md §4.2.1）。
 *
 * 三条口径：
 * - 入参是后端原样的 `ProductCardVO`，**不再做任何字段换算**（价格是字符串、评分也是字符串）。
 * - 图片按 `skuCode` 取本地素材（R12，后端不返回 URL）。
 * - 「加入购物车」直接用卡片下发的 `skuId`，省一次详情请求。
 */
const props = defineProps<{ product: ProductCardVO; wide?: boolean; compact?: boolean }>();
const cart = useCartStore();
const liked = ref(false);
const adding = ref(false);
const savingFavorite = ref(false);
async function favorite() {
  if (savingFavorite.value) return;
  savingFavorite.value = true;
  try { await setFavorite('product', props.product.id, !liked.value); liked.value = !liked.value; cart.notify(liked.value ? '已收藏' : '已取消收藏'); }
  catch (e) { cart.notify(errorMessage(e)); }
  finally { savingFavorite.value = false; }
}

const image = computed(() => props.product.mainImageUrl || imageFor(props.product.skuCode, props.product.imageAlt));
const price = computed(() => num(props.product.price));
const listPrice = computed(() => num(props.product.listPrice));
const saving = computed(() => (listPrice.value > price.value ? listPrice.value - price.value : 0));
const rating = computed(() => num(props.product.rating));

async function addToCart() {
  if (adding.value) return;
  adding.value = true;
  try {
    const ok = await cart.add(props.product.skuId);
    if (ok) cart.notify(`${props.product.name} 已加入购物车`);
  } finally {
    adding.value = false;
  }
}
</script>

<template>
  <article class="pcard" :class="{ wide, compact }">
    <RouterLink class="pmedia" :to="`/shop/product/${product.id}`" :aria-label="`查看 ${product.name} 详情`">
      <img :src="image" :alt="product.imageAlt" loading="lazy" />
      <span v-if="saving && !compact" class="save-off">省 ¥{{ yuan(saving) }}</span>
    </RouterLink>
    <button
      v-if="!compact"
      class="like"
      type="button"
      :class="{ on: liked }"
      :aria-label="liked ? '取消收藏' : '收藏'"
      :disabled="savingFavorite"
      @click="favorite"
    >
      <Icon name="star" :size="14" :weight="liked ? 'fill' : 'regular'" />
    </button>

    <div class="pbody">
      <h3 class="pname">
        <RouterLink :to="`/shop/product/${product.id}`">{{ product.name }}</RouterLink>
      </h3>
      <p v-if="!compact" class="psub">{{ product.subtitle }}</p>

      <div v-if="!compact" class="ptags">
        <span v-for="t in product.tagNames" :key="t" class="tag">{{ t }}</span>
      </div>

      <div class="pfoot">
        <p class="pprice">
          <span class="price num"><i class="sym">¥</i>{{ yuan(price) }}</span>
          <span v-if="saving" class="price old num">¥{{ yuan(listPrice) }}</span>
        </p>
        <p v-if="!compact" class="pmeta">
          <Icon name="star" :size="12" weight="fill" />
          <span class="num">{{ rating.toFixed(1) }}</span>
          <span class="dot"></span>
          <span>已售 {{ compactCount(product.soldCount) }}</span>
        </p>
      </div>

      <div v-if="!compact" class="pact">
        <button class="btn primary sm add" type="button" :disabled="adding" @click="addToCart">
          <Icon name="cart-simple" :size="14" />
          <span>{{ adding ? '加入中' : '加入购物车' }}</span>
        </button>
        <RouterLink to="/health/assessment" class="ask">看体质匹配</RouterLink>
      </div>
      <button v-else class="btn primary sm add" type="button" :disabled="adding" @click="addToCart">
        <Icon name="cart-simple" :size="14" />
        <span>{{ adding ? '加入中' : '加入购物车' }}</span>
      </button>
    </div>
  </article>
</template>

<style scoped lang="scss">
.pcard {
  position: relative;
  display: flex;
  flex-direction: column;
  height: 100%;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
  overflow: hidden;
  transition: border-color 0.24s var(--ease), box-shadow 0.24s var(--ease),
    transform 0.24s var(--ease);

  &:hover {
    transform: translateY(-3px);
    border-color: var(--brand-line);
    box-shadow: var(--shadow-md);

    .pmedia img {
      transform: scale(1.045);
    }
  }

  &.wide {
    flex-direction: row;

    .pmedia {
      width: 148px;
      flex: none;
      height: auto;
    }

    .pbody {
      padding: 14px 16px;
    }
  }

  &.compact {
    .pmedia {
      aspect-ratio: 4 / 3;
    }

    .pbody {
      gap: 8px;
      padding: 11px 12px 12px;
    }

    .pname {
      font-size: 13.5px;
      -webkit-line-clamp: 2;
      line-clamp: 2;
    }

    .pprice .price:not(.old) {
      font-size: 17px;
    }

    .add {
      width: 100%;
      justify-content: center;
    }
  }
}

.pmedia {
  position: relative;
  display: block;
  aspect-ratio: 1 / 1;
  background: var(--surface-3);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    transition: transform 0.5s var(--ease);
  }
}

.like {
  position: absolute;
  top: 10px;
  right: 10px;
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  border: 1px solid var(--line);
  border-radius: var(--radius-pill);
  background: color-mix(in srgb, var(--surface) 88%, transparent);
  color: var(--ink-3);
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.2s, color 0.2s;

  &:hover,
  &.on {
    color: var(--trade);
    opacity: 1;
  }
}

.pcard:hover .like,
.like.on {
  opacity: 1;
}

.save-off {
  position: absolute;
  left: 10px;
  bottom: 10px;
  padding: 2px 8px;
  border-radius: var(--radius-pill);
  background: var(--trade);
  color: var(--on-strong);
  font-size: 11.5px;
  font-weight: 700;
}

.pbody {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 14px;
  flex: 1;
}

.pname {
  font-size: 14.5px;
  font-weight: 600;
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;

  a:hover {
    color: var(--brand);
  }
}

.psub {
  color: var(--ink-3);
  font-size: 12.5px;
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 1;
  line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.ptags {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  min-height: 20px;
}

.pfoot {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  margin-top: auto;
  padding-top: 8px;
}

.pprice {
  display: flex;
  align-items: baseline;
  gap: 6px;

  .price:not(.old) {
    font-size: 20px;
  }

  .old {
    font-size: 12px;
  }
}

.pmeta {
  display: flex;
  align-items: center;
  gap: 4px;
  color: var(--ink-3);
  font-size: 11.5px;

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

.pact {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;

  .add {
    flex: 1;
    justify-content: center;
  }

  .ask {
    flex: none;
    font-size: 12px;
    color: var(--ink-3);

    &:hover {
      color: var(--brand);
    }
  }
}

@media (max-width: 640px) {
  .pcard.wide {
    flex-direction: column;

    .pmedia {
      width: 100%;
    }
  }

  .pact .ask {
    display: none;
  }
}
</style>
