<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useHealthStore } from '@/stores/health'
import { useShopStore } from '@/stores/shop'
import { yuan } from '@/utils/format'
import { elementColor } from '@/stores/health'

const shop = useShopStore()
const health = useHealthStore()
const router = useRouter()

const active = computed(() => shop.activeTab)
const matched = computed(() => shop.byConstitution(active.value))
const mineFirst = computed(() => active.value === health.profile.primaryConstitution)
</script>

<template>
  <div class="shop">
    <section class="panel kit-band">
      <div class="panel-title">
        <h3>方案包</h3>
        <span class="sub">按一次辨识结果配好的整周期用量</span>
      </div>
      <div class="kits">
        <article v-for="k in shop.kits" :key="k.id" class="kit">
          <div class="kit-glyph" aria-hidden="true">{{ k.glyph }}</div>
          <div class="kit-body">
            <h4>{{ k.name }}</h4>
            <p class="kit-cst tag">{{ k.constitution }}</p>
            <p class="kit-desc">{{ k.desc }}</p>
            <p class="kit-price">
              <span class="num-display price">{{ yuan(k.price) }}</span>
              <span class="orig num-data">{{ yuan(k.originalPrice) }}</span>
              <span class="count">{{ k.itemCount }} 件</span>
            </p>
            <el-button type="primary" plain @click="router.push(`/shop/product/${k.productIds[0]}`)">查看配伍</el-button>
          </div>
        </article>
      </div>
    </section>

    <section class="panel goods">
      <div class="panel-title">
        <h3>按体质选品</h3>
        <span v-if="mineFirst" class="sub match-hint">与你主导体质一致</span>
      </div>
      <div class="tabs" role="tablist" aria-label="体质筛选">
        <button
          v-for="c in shop.constitutionTabs"
          :key="c"
          role="tab"
          :aria-selected="active === c"
          class="tab"
          :class="{ on: active === c, lead: c === health.profile.primaryConstitution }"
          @click="shop.activeTab = c"
        >
          {{ c }}
        </button>
      </div>

      <p v-if="!matched.length" class="empty">
        {{ active }} 暂无匹配商品。可先做一次<a class="lk" @click="router.push('/ai/tongue')">舌象复测</a>，或逛逛<a class="lk" @click="router.push('/shop')">全部货品</a>。
      </p>

      <div class="grid">
        <article
          v-for="p in matched"
          :key="p.id"
          class="goods-card"
          role="link"
          tabindex="0"
          @click="router.push(`/shop/product/${p.id}`)"
          @keydown.enter.prevent="router.push(`/shop/product/${p.id}`)"
        >
          <div class="g-tile" :style="{ background: elementColor(p.element) }">
            <span class="g-glyph">{{ p.glyph }}</span>
          </div>
          <h4 class="g-name">{{ p.name }}</h4>
          <p class="g-sub">{{ p.subtitle }}</p>
          <p class="g-foot">
            <span class="num-display g-price">{{ yuan(p.price) }}</span>
            <span class="g-rate num-data">{{ p.rating }}</span>
          </p>
        </article>
      </div>
    </section>
  </div>
</template>

<style scoped lang="scss">
.shop {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.kits {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
}

.kit {
  display: flex;
  gap: 18px;
  padding: 16px;
  border: 1px solid $line;
  border-radius: $radius-card;
  background: #fff;
}

.kit-glyph {
  flex: none;
  width: 96px;
  height: 118px;
  border-radius: $radius-card;
  background: $ink;
  color: #f0f3ee;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: $serif;
  font-size: 42px;
}

.kit-body {
  h4 {
    font-size: 17px;
    margin-bottom: 6px;
  }
}

.kit-cst {
  margin: 0 0 6px;
}

.kit-desc {
  margin: 0 0 8px;
  font-size: 13px;
  color: $text-2;
  line-height: 1.7;
}

.kit-price {
  margin: 0 0 12px;

  .price {
    color: $cinnabar;
    font-size: 22px;
  }

  .orig {
    margin-left: 8px;
    font-size: 12px;
    color: $text-3;
    text-decoration: line-through;
  }

  .count {
    margin-left: 8px;
    font-size: 12px;
    color: $text-3;
  }
}

.match-hint {
  color: $jade;
}

.tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 18px;
}

.tab {
  border: 1px solid $line-strong;
  background: transparent;
  color: $text-2;
  border-radius: $radius-chip;
  padding: 4px 14px;
  font-size: 13px;
  cursor: pointer;
  font-family: $sans;

  &:hover {
    border-color: $ink;
    color: $ink;
  }

  &.lead {
    border-color: rgba(181, 66, 54, 0.4);
    color: $cinnabar;
  }

  &.on {
    background: $ink;
    border-color: $ink;
    color: #fff;

    &.lead {
      background: $cinnabar;
      border-color: $cinnabar;
    }
  }
}

.empty {
  color: $text-2;

  .lk {
    color: $cinnabar;
    cursor: pointer;
  }
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  gap: 18px;
}

.goods-card {
  cursor: pointer;
  border-radius: $radius-card;

  &:hover .g-tile {
    transform: translateY(-2px);
  }
}

.g-tile {
  aspect-ratio: 4 / 5;
  border-radius: $radius-card;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 10px;
  transition: transform 0.18s ease;
}

.g-glyph {
  font-family: $serif;
  font-size: 56px;
  color: rgba(255, 255, 255, 0.92);
}

.g-name {
  font-size: 15px;
}

.g-sub {
  margin: 2px 0 6px;
  font-size: 12px;
  color: $text-3;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.g-foot {
  margin: 0;
  display: flex;
  align-items: baseline;
  gap: 10px;

  .g-price {
    color: $cinnabar;
    font-size: 18px;
  }

  .g-rate {
    font-size: 12px;
    color: $text-3;
  }
}
</style>
