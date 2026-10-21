<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import ChiSticks from '@/components/ChiSticks.vue'
import { elementColor, useHealthStore } from '@/stores/health'

const health = useHealthStore()
const router = useRouter()

const basics = computed(() => [
  { k: '年龄', v: `${health.profile.age} 岁` },
  { k: '身高', v: `${health.profile.height} cm` },
  { k: '体重', v: `${health.profile.weight} kg` },
  { k: '首次辨识', v: '2026-06-21' },
  { k: '辨识方式', v: '问卷 + 舌象' },
  { k: '复测周期', v: '每 14 天' },
])

const chiHistory = [
  { date: '06-21', score: 88 },
  { date: '07-19', score: 86 },
  { date: '08-16', score: 83 },
  { date: '09-16', score: 81 },
  { date: '10-14', score: 72 },
]

const groupElement: Record<string, string> = {
  diet: 'earth',
  routine: 'metal',
  meridian: 'fire',
  mood: 'wood',
}
</script>

<template>
  <div class="profile">
    <section class="panel head">
      <div class="head-left">
        <h2 class="name">{{ health.profile.name }}</h2>
        <p class="tagline">
          主导体质
          <span class="dom">{{ health.profile.primaryConstitution }}</span>
          · 兼见 {{ health.profile.secondaryConstitution }}
        </p>
        <p class="src">辨识依据：36 题问卷 + 两次舌象复测，方案每两周随复测更新。</p>
      </div>
      <dl class="basics">
        <div v-for="b in basics" :key="b.k">
          <dt>{{ b.k }}</dt>
          <dd class="num-data">{{ b.v }}</dd>
        </div>
      </dl>
    </section>

    <section class="panel plan-book">
      <div class="panel-title">
        <h3>调理方案</h3>
        <span class="sub">第 3 版 · 2026-10-04 起生效</span>
      </div>
      <div class="book">
        <div v-for="g in health.careGroups" :key="g.key" class="col">
          <div class="col-head">
            <span class="el-dot" :style="{ background: elementColor(groupElement[g.key]) }" aria-hidden="true" />
            <h4>{{ g.title }}</h4>
            <span class="el-label">{{ g.elementLabel }}</span>
          </div>
          <ul class="rule-list">
            <li v-for="item in g.items" :key="item.id" class="rx">
              <div class="rx-title">
                {{ item.title }}
                <span v-if="item.time" class="rx-time num-data">{{ item.time }}</span>
              </div>
              <p class="rx-detail">{{ item.detail }}</p>
            </li>
          </ul>
        </div>
      </div>
    </section>

    <div class="grid2">
      <section class="panel">
        <div class="panel-title">
          <h3>气虚积分走势</h3>
          <span class="sub">分越低越好</span>
        </div>
        <ul class="hist">
          <li v-for="h in chiHistory" :key="h.date">
            <span class="h-date num-data">{{ h.date }}</span>
            <ChiSticks :filled="Math.round(h.score / 10)" :total="10" :stick-h="18" :color="elementColor('earth')" :animate="false" />
            <span class="h-score num-data">{{ h.score }}</span>
          </li>
        </ul>
        <p class="gain">半年降了 <b>16</b> 分 —— 每次复测变好，就添一筹。</p>
      </section>

      <section class="panel">
        <div class="panel-title"><h3>随访提醒</h3></div>
        <ul class="rule-list">
          <li v-for="r in health.reminders" :key="r.id">
            <span>{{ r.title }}</span>
            <span class="r-time num-data">{{ r.time }}</span>
            <span class="tag">{{ r.channel }}</span>
          </li>
        </ul>
        <div class="cta-row">
          <el-button plain @click="router.push('/ai/tongue')">去做本周舌象复测</el-button>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped lang="scss">
.profile {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.head {
  display: flex;
  justify-content: space-between;
  gap: 40px;
}

.name {
  font-size: $fs-28;
  margin-bottom: 6px;
}

.tagline {
  margin: 0 0 4px;
  color: $text-2;

  .dom {
    font-family: $serif;
    font-size: 20px;
    font-weight: 600;
    color: $cinnabar;
    margin: 0 6px;
  }
}

.src {
  margin: 0;
  font-size: 13px;
  color: $text-3;
}

.basics {
  display: grid;
  grid-template-columns: repeat(3, auto);
  gap: 6px 34px;
  margin: 0;
  padding: 4px 0 0;

  div {
    display: flex;
    gap: 10px;
    align-items: baseline;
  }

  dt {
    font-size: 12px;
    color: $text-3;
    white-space: nowrap;
  }

  dd {
    margin: 0;
    font-size: 14px;
    color: $text-1;
  }
}

.book {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 28px;
}

.col-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;

  h4 {
    font-size: 16px;
  }

  .el-dot {
    width: 8px;
    height: 8px;
    border-radius: 2px;
  }

  .el-label {
    font-size: 12px;
    color: $text-3;
    margin-left: auto;
  }
}

.rx {
  display: block;

  .rx-title {
    display: flex;
    justify-content: space-between;
    gap: 8px;
    font-size: 14px;
    color: $text-1;
  }

  .rx-time {
    color: $text-3;
    font-size: 12px;
  }

  .rx-detail {
    margin: 2px 0 0;
    font-size: 12px;
    line-height: 1.7;
    color: $text-3;
  }
}

.grid2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
}

.hist {
  margin: 0;
  padding: 0;
  list-style: none;

  li {
    display: flex;
    align-items: center;
    gap: 14px;
    padding: 6px 0;
  }

  .h-date {
    width: 44px;
    color: $text-3;
    font-size: 13px;
  }

  .h-score {
    margin-left: auto;
    font-size: 14px;
    color: $text-2;
  }
}

.gain {
  margin: 12px 0 0;
  font-size: 13px;
  color: $text-2;

  b {
    color: $jade;
    font-size: 16px;
  }
}

.r-time {
  margin-left: auto;
  font-size: 13px;
  color: $text-2;
}

.cta-row {
  margin-top: 16px;
}
</style>
