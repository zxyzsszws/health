<script setup lang="ts">
import { computed, onMounted, ref, shallowRef } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import ChiSticks from '@/components/ChiSticks.vue'
import { elementColor, useHealthStore } from '@/stores/health'
import { useUserStore } from '@/stores/user'

const health = useHealthStore()
const user = useUserStore()
const router = useRouter()

const doneRatio = computed(() => health.todayDone / health.todayTotal)

function toggle(id: string) {
  const item = health.todayItems.find((i) => i.id === id)
  if (item) item.done = !item.done
}

const topConstitutions = computed(() =>
  [...health.constitutions]
    .filter((c) => c.code !== 'pinghe')
    .sort((a, b) => b.score - a.score)
    .slice(0, 4),
)

const chartEl = ref<HTMLElement | null>(null)
const chart = shallowRef<echarts.ECharts>()

onMounted(() => {
  if (!chartEl.value) return
  chart.value = echarts.init(chartEl.value)
  chart.value.setOption({
    grid: { left: 8, right: 8, top: 26, bottom: 4, containLabel: true },
    tooltip: { trigger: 'axis' },
    legend: {
      top: 0,
      right: 0,
      itemWidth: 14,
      itemHeight: 2,
      textStyle: { color: '#53645f', fontSize: 12 },
    },
    xAxis: {
      type: 'category',
      data: health.scoreTrend.dates,
      axisLine: { lineStyle: { color: 'rgba(18,58,60,0.26)' } },
      axisTick: { show: false },
      axisLabel: { color: '#7d8b86', fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: 'rgba(18,58,60,0.08)' } },
      axisLabel: { color: '#7d8b86', fontSize: 11 },
    },
    series: [
      {
        name: '气虚积分',
        type: 'line',
        data: health.scoreTrend.qixu,
        symbol: 'none',
        lineStyle: { color: '#b54236', width: 2 },
        areaStyle: { color: 'rgba(181,66,54,0.08)' },
      },
      {
        name: '平和积分',
        type: 'line',
        data: health.scoreTrend.pinghe,
        symbol: 'none',
        lineStyle: { color: '#2e5b6f', width: 2 },
        areaStyle: { color: 'rgba(46,91,111,0.07)' },
      },
    ],
  })
})
</script>

<template>
  <div class="home">
    <section class="chou-band panel">
      <div class="chou-left">
        <p class="chou-eyebrow">连续调理</p>
        <div class="chou-figure">
          <span class="num-display chou-num">{{ user.streakDays }}</span>
          <span class="chou-unit">天</span>
          <ChiSticks class="chou-sticks" :filled="8" :total="10" :stick-h="44" color="var(--cinnabar)" />
        </div>
        <p class="chou-today">
          今日已添 <b class="num-data">{{ health.todayDone }}</b> 筹，共 {{ health.todayTotal }} 筹。
          <span class="chou-judge" :class="{ good: doneRatio >= 0.5 }">
            {{ doneRatio >= 0.5 ? '过半，今天这根筹添得稳。' : '刚开头，晚上把艾灸补上。' }}
          </span>
        </p>
      </div>
      <div class="chou-right">
        <p class="judge-line">
          当前主导体质<span class="dom">{{ health.profile.primaryConstitution }}</span>
          兼见 {{ health.profile.secondaryConstitution }}
        </p>
        <div class="quick">
          <el-button type="primary" size="large" @click="router.push('/ai/tongue')">开始舌诊</el-button>
          <el-button size="large" plain @click="router.push('/shop')">按体质选品</el-button>
        </div>
      </div>
    </section>

    <div class="grid">
      <section class="panel plan">
        <div class="panel-title">
          <h3>今日调理方案</h3>
          <span class="sub">两周复盘前的第 9 天 · 点条目打勾</span>
        </div>
        <div v-for="g in health.careGroups" :key="g.key" class="group">
          <div class="group-head">
            <span class="g-name">{{ g.title }}</span>
            <span class="g-el" :style="{ color: elementColor(g.key === 'diet' ? 'earth' : g.key === 'routine' ? 'metal' : g.key === 'meridian' ? 'fire' : 'wood') }">{{ g.elementLabel }}</span>
          </div>
          <ul class="rule-list">
            <li
              v-for="item in g.items"
              :key="item.id"
              class="plan-item"
              :class="{ done: item.done }"
              role="button"
              tabindex="0"
              @click="toggle(item.id)"
              @keydown.enter.prevent="toggle(item.id)"
            >
              <span class="tick" :class="{ on: item.done }" aria-hidden="true" />
              <span class="p-title">{{ item.title }}</span>
              <span class="p-detail">{{ item.detail }}</span>
              <span v-if="item.time" class="p-time num-data">{{ item.time }}</span>
            </li>
          </ul>
        </div>
      </section>

      <aside class="side">
        <section class="panel">
          <div class="panel-title">
            <h3>体质筹码</h3>
            <router-link class="sub link" to="/ai/tongue/report/r1">完整报告</router-link>
          </div>
          <ul class="chi-rows">
            <li v-for="c in topConstitutions" :key="c.code">
              <span class="c-name">{{ c.name }}</span>
              <ChiSticks :filled="Math.round(c.score / 10)" :total="10" :stick-h="20" :color="elementColor(c.element)" :animate="false" />
              <span class="c-score num-data" :class="{ lead: c.dominant }">{{ c.score }}</span>
            </li>
          </ul>
          <p class="hint">首位超 60 分即为主导体质；朱色为需重点调理的一筹。</p>
        </section>

        <section class="panel">
          <div class="panel-title"><h3>近 30 天走势</h3></div>
          <div ref="chartEl" class="chart" />
        </section>

        <section class="panel">
          <div class="panel-title"><h3>今日提醒</h3></div>
          <ul class="rule-list">
            <li v-for="r in health.reminders" :key="r.id">
              <span class="r-title">{{ r.title }}</span>
              <span class="r-time num-data">{{ r.time }}</span>
              <span class="tag">{{ r.channel }}</span>
            </li>
          </ul>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped lang="scss">
.home {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.chou-band {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 32px;
}

.chou-eyebrow {
  margin: 0 0 2px;
  font-size: 13px;
  color: $text-2;
}

.chou-figure {
  display: flex;
  align-items: flex-end;
  gap: 10px;
}

.chou-num {
  font-size: $fs-56;
  line-height: 1;
  color: $ink;
}

.chou-unit {
  font-family: $serif;
  font-size: 18px;
  color: $ink;
  padding-bottom: 8px;
}

.chou-sticks {
  padding-bottom: 6px;
}

.chou-today {
  margin: 10px 0 0;
  color: $text-2;

  b {
    color: $cinnabar;
    font-size: 16px;
  }
}

.chou-judge {
  display: block;
  margin-top: 2px;
  color: $text-3;

  &.good {
    color: $jade;
  }
}

.chou-right {
  text-align: right;

  .judge-line {
    margin: 0 0 14px;
    color: $text-2;
    font-size: 13px;
  }

  .dom {
    font-family: $serif;
    font-size: 22px;
    font-weight: 600;
    color: $cinnabar;
    margin: 0 10px 0 6px;
  }
}

.grid {
  display: grid;
  grid-template-columns: minmax(0, 1.25fr) minmax(340px, 1fr);
  gap: 20px;
  align-items: start;
}

.group {
  margin-bottom: 14px;

  &:last-child {
    margin-bottom: 0;
  }
}

.group-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 2px;

  .g-name {
    font-family: $serif;
    font-size: 15px;
    font-weight: 600;
    color: $ink;
  }

  .g-el {
    font-size: 12px;
  }
}

.plan-item {
  cursor: pointer;
  transition: background 0.15s;

  &:hover {
    background: rgba(18, 58, 60, 0.035);
  }

  .tick {
    flex: none;
    width: 14px;
    height: 14px;
    border: 1.5px solid $line-strong;
    border-radius: 3px;
    position: relative;
    top: 2px;

    &.on {
      background: $jade;
      border-color: $jade;

      &::after {
        content: '';
        position: absolute;
        left: 4px;
        top: 1px;
        width: 4px;
        height: 8px;
        border: solid #fff;
        border-width: 0 1.5px 1.5px 0;
        transform: rotate(42deg);
      }
    }
  }

  .p-title {
    min-width: 160px;
    color: $text-1;
  }

  .p-detail {
    color: $text-3;
    font-size: 13px;
    flex: 1;
  }

  .p-time {
    color: $text-2;
    font-size: 13px;
  }

  &.done .p-title {
    color: $text-3;
    text-decoration: line-through;
    text-decoration-color: rgba(18, 58, 60, 0.3);
  }
}

.side {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.link {
  color: $cinnabar;
  text-decoration: none;

  &:hover {
    text-decoration: underline;
  }
}

.chi-rows {
  margin: 0;
  padding: 0;
  list-style: none;

  li {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 7px 0;
  }

  .c-name {
    width: 62px;
    font-size: 13px;
    color: $text-1;
  }

  .c-score {
    margin-left: auto;
    font-size: 14px;
    color: $text-2;

    &.lead {
      color: $cinnabar;
      font-weight: 600;
    }
  }
}

.hint {
  margin: 8px 0 0;
  font-size: 12px;
  color: $text-3;
}

.chart {
  height: 180px;
}

.r-title {
  flex: 1;
}

.r-time {
  color: $text-2;
  font-size: 13px;
}
</style>
