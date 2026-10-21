<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import ChiSticks from '@/components/ChiSticks.vue'
import TongueFigure from '@/components/TongueFigure.vue'
import { elementColor, useHealthStore } from '@/stores/health'
import { useShopStore } from '@/stores/shop'
import { yuan } from '@/utils/format'

const health = useHealthStore()
const shop = useShopStore()
const router = useRouter()

const sorted = computed(() =>
  [...health.constitutions].sort((a, b) => b.score - a.score),
)

const topKit = computed(() => shop.kits[0])

function delta(c: { score: number; prevScore?: number }): number | null {
  if (c.prevScore === undefined) return null
  return c.score - c.prevScore
}
</script>

<template>
  <div class="report">
    <section class="panel masthead">
      <div>
        <h2 class="r-title">舌象分析报告</h2>
        <p class="r-meta num-data">2026-10-14 08:12 · 编号 #R2 · 对比基线 2026-09-30 #R1</p>
      </div>
      <div class="verdict">
        主导<span class="v-dom">{{ health.profile.primaryConstitution }}</span>
        <span class="v-improve">较上月好转</span>
      </div>
    </section>

    <div class="cols">
      <section class="panel tongue">
        <div class="panel-title"><h3>舌体所见</h3></div>
        <div class="tongue-fig">
          <TongueFigure :size="170" />
        </div>
        <ul class="rule-list">
          <li v-for="a in health.tongueAspects" :key="a.label">
            <span class="a-label">{{ a.label }}</span>
            <span class="a-value">{{ a.value }}</span>
            <span class="a-note">{{ a.note }}</span>
          </li>
        </ul>
        <p class="read">合参：舌淡胖有齿痕、苔薄白而润，是典型的气虚兼阳不足之象；齿痕与苔厚都在减退。</p>
      </section>

      <section class="panel chi">
        <div class="panel-title">
          <h3>九种体质筹码</h3>
          <span class="sub">满筹 100 · 朱色为首位</span>
        </div>
        <ul class="chi-rows">
          <li v-for="c in sorted" :key="c.code">
            <span class="c-name">{{ c.name }}</span>
            <span class="c-el" :style="{ color: elementColor(c.element) }">{{ c.elementLabel }}</span>
            <ChiSticks :filled="Math.round(c.score / 10)" :total="10" :stick-h="22" :color="c.dominant ? 'var(--cinnabar)' : elementColor(c.element)" />
            <span class="c-score num-data">{{ c.score }}</span>
            <span
              v-if="delta(c) !== null && delta(c) !== 0"
              class="c-delta num-data"
              :class="{ down: (delta(c) as number) < 0 }"
            >{{ (delta(c) as number) > 0 ? '+' : '' }}{{ delta(c) }}</span>
          </li>
        </ul>
      </section>
    </div>

    <div class="cols cols2">
      <section class="panel">
        <div class="panel-title"><h3>调理方向</h3></div>
        <ul class="rule-list advice">
          <li><span class="ad-k">补气健脾</span><span>黄芪党参代茶饮续用两周，晨起空腹一次</span></li>
          <li><span class="ad-k">温阳不散</span><span>艾灸足三里 + 睡前足浴，把阳虚那一筹压进 50</span></li>
          <li><span class="ad-k">动则生阳</span><span>八段锦前两式，隔日一次，微微汗出即止</span></li>
        </ul>
      </section>

      <section class="panel kit">
        <div class="panel-title"><h3>按本次结果配伍</h3></div>
        <div class="kit-row">
          <div class="kit-glyph" aria-hidden="true">包</div>
          <div class="kit-body">
            <h4>{{ topKit.name }}</h4>
            <p>{{ topKit.desc }}</p>
            <p class="kit-price">
              <span class="num-display price">{{ yuan(topKit.price) }}</span>
              <span class="orig num-data">{{ yuan(topKit.originalPrice) }}</span>
            </p>
          </div>
        </div>
        <el-button type="primary" @click="router.push('/shop')">进店看全部配伍</el-button>
      </section>
    </div>
  </div>
</template>

<style scoped lang="scss">
.report {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.masthead {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
}

.r-title {
  font-size: $fs-28;
}

.r-meta {
  margin: 6px 0 0;
  font-size: 13px;
  color: $text-3;
}

.verdict {
  color: $text-2;

  .v-dom {
    font-family: $serif;
    font-size: 24px;
    font-weight: 600;
    color: $cinnabar;
    margin-left: 6px;
  }
}

.v-improve {
  display: block;
  margin-top: 4px;
  text-align: right;
  font-size: 12px;
  color: $jade;
}

.cols {
  display: grid;
  grid-template-columns: 380px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.cols2 {
  grid-template-columns: minmax(0, 1fr) 380px;
}

.tongue-fig {
  display: flex;
  justify-content: center;
  padding: 6px 0 14px;
}

.a-label {
  width: 40px;
  color: $text-3;
  font-size: 13px;
}

.a-value {
  min-width: 110px;
  font-weight: 600;
  color: $ink;
}

.a-note {
  font-size: 13px;
  color: $text-2;
}

.read {
  margin: 14px 0 0;
  padding-top: 12px;
  border-top: 1px solid $line-strong;
  font-size: 13px;
  line-height: 1.9;
  color: $text-2;
}

.chi-rows {
  margin: 0;
  padding: 0;
  list-style: none;

  li {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 5px 0;
  }

  .c-name {
    width: 60px;
    font-size: 13px;
  }

  .c-el {
    width: 14px;
    font-size: 12px;
  }

  .c-score {
    margin-left: auto;
    width: 32px;
    text-align: right;
  }

  .c-delta {
    width: 36px;
    text-align: right;
    font-size: 12px;
    color: $cinnabar;

    &.down {
      color: $jade;
    }
  }
}

.advice {
  .ad-k {
    min-width: 88px;
    font-family: $serif;
    font-weight: 600;
    color: $ink;
  }

  span:last-child {
    font-size: 13px;
    color: $text-2;
  }
}

.kit-row {
  display: flex;
  gap: 16px;
  margin-bottom: 16px;
}

.kit-glyph {
  flex: none;
  width: 84px;
  height: 84px;
  border-radius: $radius-card;
  background: $ink;
  color: #f0f3ee;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: $serif;
  font-size: 34px;
}

.kit-body {
  h4 {
    font-size: 16px;
    margin-bottom: 4px;
  }

  p {
    margin: 0;
    font-size: 13px;
    color: $text-2;
  }
}

.kit-price {
  margin-top: 8px !important;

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
}
</style>
