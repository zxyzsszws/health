<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { elementColor } from '@/stores/health'
import { useShopStore } from '@/stores/shop'
import { useHealthStore } from '@/stores/health'
import { yuan } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const shop = useShopStore()
const health = useHealthStore()

const product = computed(() => shop.detail(String(route.params.id)) ?? shop.products[0])
const qty = ref(1)

const fit = computed(() =>
  product.value.matchedConstitutions.includes(health.profile.primaryConstitution),
)

function addCart() {
  shop.cartCount += qty.value
  ElMessage.success(`已加入购物车 · ${product.value.name} ×${qty.value}`)
}
</script>

<template>
  <div class="detail">
    <div class="tile panel">
      <div class="big-tile" :style="{ background: elementColor(product.element) }">
        <span class="big-glyph">{{ product.glyph }}</span>
      </div>
      <p class="tile-cap">{{ product.subtitle }}</p>
      <button class="back" @click="router.push('/shop')">返回商城</button>
    </div>

    <div class="info">
      <h2 class="p-name">{{ product.name }}</h2>
      <div class="price-row panel">
        <span class="num-display p-price">{{ yuan(product.price) }}</span>
        <span class="p-meta num-data">满 199 免运费 · 库存 {{ product.stock }} · 已售 {{ product.sold }}</span>
      </div>

      <ul class="rule-list specs">
        <li>
          <span class="s-k">适配体质</span>
          <span class="s-v">
            <span v-for="c in product.matchedConstitutions" :key="c" class="tag fit-tag">{{ c }}</span>
          </span>
        </li>
        <li>
          <span class="s-k">你的体质</span>
          <span class="s-v">
            <template v-if="fit">
              <span class="fit-yes">与主导体质（{{ health.profile.primaryConstitution }}）相符，可按两周量入手。</span>
            </template>
            <template v-else>
              <span class="fit-no">你主导为 {{ health.profile.primaryConstitution }}，本品面向 {{ product.matchedConstitutions.join('、') }}；先做一次舌诊复测更稳妥。</span>
            </template>
          </span>
        </li>
        <li>
          <span class="s-k">用法用量</span>
          <span class="s-v">每日一至两次，饭后温水送服；连用不超过四周，症状不变即停并复测。</span>
        </li>
        <li>
          <span class="s-k">配伍禁忌</span>
          <span class="s-v">感冒发热期间暂停；不与萝卜、浓茶同服。</span>
        </li>
      </ul>

      <div class="buy-row">
        <span class="qty-label">数量</span>
        <el-input-number v-model="qty" :min="1" :max="9" />
        <el-button type="primary" size="large" @click="addCart">加入购物车</el-button>
        <el-button size="large" plain @click="addCart">立即调理</el-button>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.detail {
  display: grid;
  grid-template-columns: 400px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.tile {
  position: sticky;
  top: 96px;
}

.big-tile {
  aspect-ratio: 1;
  border-radius: $radius-card;
  display: flex;
  align-items: center;
  justify-content: center;
}

.big-glyph {
  font-family: $serif;
  font-size: 150px;
  color: rgba(255, 255, 255, 0.92);
}

.tile-cap {
  margin: 12px 0 0;
  color: $text-2;
  font-size: 13px;
}

.back {
  margin-top: 16px;
  background: none;
  border: none;
  color: $text-3;
  font-size: 13px;
  cursor: pointer;
  padding: 0;
  font-family: $sans;

  &:hover {
    color: $cinnabar;
  }
}

.info {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.p-name {
  font-size: $fs-28;
}

.price-row {
  display: flex;
  align-items: baseline;
  gap: 16px;

  .p-price {
    color: $cinnabar;
    font-size: $fs-40;
  }

  .p-meta {
    font-size: 12px;
    color: $text-3;
  }
}

.specs {
  background: $surface;
  border-radius: $radius-card;
  padding: 6px 22px;

  .s-k {
    flex: none;
    width: 84px;
    font-family: $serif;
    font-weight: 600;
    color: $ink;
  }

  .s-v {
    flex: 1;
    font-size: 14px;
    color: $text-2;
  }
}

.fit-tag {
  margin-right: 6px;
}

.fit-yes {
  color: $jade;
}

.fit-no {
  color: $text-1;
}

.buy-row {
  display: flex;
  align-items: center;
  gap: 14px;

  .qty-label {
    color: $text-2;
  }
}
</style>
