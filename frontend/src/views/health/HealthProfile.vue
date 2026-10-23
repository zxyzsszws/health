<script setup lang="ts">
import { computed, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import BaseChart from '@/components/Charts/BaseChart.vue';
import ProductCard from '@/components/ProductCard.vue';
import { bloodPressureSeries, carePlan, examItems, profile, reports, sleepSeries, vitalCards, weightSeries } from '@/api/health';
import { useCards } from '@/composables/useCards';
import { useUserStore } from '@/stores/user';

const user = useUserStore();
type SeriesKey = 'bp' | 'weight' | 'sleep';
const seriesKey = ref<SeriesKey>('bp');

function css(name: string): string {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

const vitalTabs: { key: SeriesKey; label: string; unit: string }[] = [
  { key: 'bp', label: '血压', unit: 'mmHg' },
  { key: 'weight', label: '体重', unit: 'kg' },
  { key: 'sleep', label: '睡眠', unit: '小时' },
];

const abnormal = examItems.filter((i) => i.flag !== 'normal');
const normalItems = examItems.filter((i) => i.flag === 'normal');

const chartOption = computed(() => {
  // 依赖主题，切换深/浅时重新取色
  void user.theme;
  const ink2 = css('--ink-2');
  const line = css('--line');
  const days = bloodPressureSeries.map((p) => p.day);
  const base = {
    grid: { left: 42, right: 16, top: 26, bottom: 26 },
    tooltip: { trigger: 'axis', axisPointer: { type: 'line', lineStyle: { color: ink2 } } },
    xAxis: {
      type: 'category',
      data: days,
      axisLine: { lineStyle: { color: line } },
      axisTick: { show: false },
      axisLabel: { color: ink2, fontSize: 11, interval: 1 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: line, type: 'dashed' } },
      axisLabel: { color: ink2, fontSize: 11 },
    },
  };

  if (seriesKey.value === 'bp') {
    return {
      ...base,
      legend: { data: ['收缩压', '舒张压'], right: 0, top: 0, textStyle: { color: ink2, fontSize: 11 } },
      yAxis: { ...base.yAxis, min: 60, max: 160 },
      series: [
        {
          name: '收缩压',
          type: 'line',
          smooth: 0.35,
          symbol: 'circle',
          symbolSize: 5,
          data: bloodPressureSeries.map((p) => p.systolic),
          lineStyle: { width: 2.4, color: css('--chart-1') },
          itemStyle: { color: css('--chart-1') },
          areaStyle: { color: css('--chart-1'), opacity: 0.08 },
          markLine: {
            silent: true,
            symbol: 'none',
            label: { formatter: '140 警戒', color: css('--trade'), fontSize: 10, position: 'insideEndTop' },
            lineStyle: { color: css('--trade'), type: 'dashed', width: 1 },
            data: [{ yAxis: 140 }],
          },
        },
        {
          name: '舒张压',
          type: 'line',
          smooth: 0.35,
          symbol: 'circle',
          symbolSize: 5,
          data: bloodPressureSeries.map((p) => p.diastolic),
          lineStyle: { width: 2, color: css('--chart-3') },
          itemStyle: { color: css('--chart-3') },
        },
      ],
    };
  }

  const isWeight = seriesKey.value === 'weight';
  return {
    ...base,
    yAxis: {
      ...base.yAxis,
      min: isWeight ? 67 : 5,
      max: isWeight ? 70 : 9,
    },
    series: [
      {
        name: isWeight ? '体重' : '睡眠时长',
        type: 'line',
        smooth: 0.35,
        symbol: 'circle',
        symbolSize: 5,
        data: isWeight ? weightSeries : sleepSeries,
        lineStyle: { width: 2.4, color: css('--chart-1') },
        itemStyle: { color: css('--chart-1') },
        areaStyle: { color: css('--chart-1'), opacity: 0.1 },
      },
    ],
  };
});

const kitIds = ref(['sku-chenpu', 'sku-footbath', 'sku-scale']);
const { cards: kitCards } = useCards(kitIds);
const planOpen = ref(carePlan.groups[0].title);
const showNormal = ref(false);
</script>

<template>
  <div class="container health">
    <section class="profile card">
      <div class="profile-id">
        <span class="avatar">{{ profile.nickname.slice(0, 1) }}</span>
        <div>
          <h1>{{ profile.nickname }}<em>{{ profile.age }} 岁 · {{ profile.gender }} · {{ profile.bloodType }} 型</em></h1>
          <p class="profile-chips">
            <span class="chip">身高 {{ profile.height }} cm</span>
            <span class="chip tag-jade">体质 {{ profile.constitution }}</span>
            <span class="chip">档案更新 {{ profile.updatedAt }}</span>
          </p>
        </div>
      </div>
      <div class="profile-side">
        <div class="profile-history">
          <p><strong>过敏史</strong>{{ profile.allergies.join('、') }}</p>
          <p><strong>慢性病史</strong>{{ profile.chronic.join('、') }}</p>
        </div>
        <RouterLink to="/ai/tongue" class="btn ghost sm">更新舌象</RouterLink>
      </div>
    </section>

    <section class="vitals">
      <article v-for="v in vitalCards" :key="v.type" class="vital card" :class="v.state">
        <p class="vital-label">
          {{ v.label }}
          <span v-if="v.state !== 'normal'" class="state">{{ v.state === 'watch' ? '关注' : '异常' }}</span>
        </p>
        <p class="vital-value">
          <span class="num">{{ v.value }}</span>
          <em>{{ v.unit }}</em>
        </p>
        <p class="vital-delta">
          <Icon :name="v.trend === 'up' ? 'trend-up' : v.trend === 'down' ? 'trend-down' : 'pulse'" :size="13" />
          <span class="num">{{ v.delta }}</span>
          <span class="vital-note">{{ v.note }}</span>
        </p>
      </article>
    </section>

    <div class="cols">
      <div class="col-main">
        <section class="block card">
          <header class="block-head">
            <h2>近 14 天趋势</h2>
            <div class="tabs">
              <button
                v-for="t in vitalTabs"
                :key="t.key"
                type="button"
                :class="{ on: seriesKey === t.key }"
                @click="seriesKey = t.key"
              >
                {{ t.label }}
              </button>
            </div>
          </header>
          <BaseChart :option="chartOption" height="276px" />
          <p class="block-foot">
            <Icon name="warning-circle" :size="14" />
            <span>数据来源：手动记录与设备同步。示例曲线，仅供界面展示，不构成诊断。</span>
          </p>
        </section>

        <section class="block card">
          <header class="block-head">
            <h2>体检异常项</h2>
            <RouterLink :to="`/health/report/${reports[0].id}`" class="block-link">
              查看完整报告 <Icon name="arrow-right" :size="13" />
            </RouterLink>
          </header>
          <p class="block-sub">{{ reports[0].hospital }} · {{ reports[0].date }} · 共 {{ reports[0].items }} 项，{{ abnormal.length }} 项异常</p>

          <ul class="exam">
            <li v-for="item in abnormal" :key="item.short" class="exam-item">
              <div class="exam-top">
                <p class="exam-name">
                  {{ item.name }}
                  <em>{{ item.short }}</em>
                </p>
                <p class="exam-value" :class="item.flag">
                  <span class="num">{{ item.value }}</span>
                  <i>{{ item.unit }}</i>
                  <small>参考 {{ item.reference }}</small>
                </p>
              </div>
              <dl class="exam-read">
                <div>
                  <dt>西医</dt>
                  <dd>{{ item.western }}</dd>
                </div>
                <div>
                  <dt>中医</dt>
                  <dd>{{ item.tcm }}</dd>
                </div>
              </dl>
            </li>
          </ul>

          <div class="exam-normal">
            <button type="button" class="fold" @click="showNormal = !showNormal">
              <Icon name="list-checks" :size="14" />
              <span>其余 {{ normalItems.length }} 项均在参考范围内</span>
              <Icon :name="showNormal ? 'caret-down' : 'caret-right'" :size="12" />
            </button>
            <ul v-if="showNormal" class="normal-list">
              <li v-for="n in normalItems" :key="n.short">
                <span>{{ n.short }}</span>
                <b class="num">{{ n.value }}</b>
                <i>{{ n.unit }}</i>
              </li>
            </ul>
          </div>
        </section>

        <section class="block card">
          <header class="block-head">
            <h2>调理方案</h2>
            <p class="block-sub">{{ carePlan.syndrome }} · 更新于 {{ carePlan.updatedAt }}</p>
          </header>
          <div class="plan">
            <section v-for="g in carePlan.groups" :key="g.title" class="plan-group" :class="{ open: planOpen === g.title }">
              <button type="button" @click="planOpen = planOpen === g.title ? '' : g.title">
                <span class="plan-icon"><Icon :name="g.icon" :size="17" /></span>
                <strong>{{ g.title }}</strong>
                <em>{{ g.items.length }} 条</em>
                <Icon :name="planOpen === g.title ? 'caret-down' : 'caret-right'" :size="12" />
              </button>
              <Transition name="drop">
                <ul v-if="planOpen === g.title" class="plan-items">
                  <li v-for="line in g.items" :key="line">{{ line }}</li>
                </ul>
              </Transition>
            </section>
          </div>
        </section>
      </div>

      <aside class="col-side">
        <section class="block card">
          <header class="block-head"><h2>方案对应商品</h2></header>
          <div class="side-kits">
            <ProductCard v-for="c in kitCards" :key="c.id" :product="c" compact />
          </div>
          <RouterLink to="/shop/list?cat=养生茶饮" class="btn ghost sm block">
            看全部养生茶饮
          </RouterLink>
        </section>

        <section class="block card">
          <header class="block-head"><h2>报告历史</h2></header>
          <ul class="reports">
            <li v-for="r in reports" :key="r.id">
              <RouterLink :to="`/health/report/${r.id}`" class="report-link">
                <p class="report-date">{{ r.date }}</p>
                <p class="report-hosp">{{ r.hospital }}</p>
                <p class="report-meta">
                  <span>{{ r.items }} 项</span>
                  <em :class="{ bad: r.abnormal > 2 }">{{ r.abnormal }} 项异常</em>
                </p>
                <p class="report-sum">{{ r.summary }}</p>
                <span class="report-go">
                  报告详情 <Icon name="arrow-right" :size="12" />
                </span>
              </RouterLink>
            </li>
          </ul>
        </section>

        <section class="block card remind">
          <header class="block-head"><h2>随访提醒</h2></header>
          <ul>
            <li><Icon name="clock" :size="15" /><span>10 月 18 日前复查血脂四项</span></li>
            <li><Icon name="thermometer" :size="15" /><span>每日 07:30 记录晨起血压</span></li>
            <li><Icon name="scan" :size="15" /><span>舌象满 30 天建议复测</span></li>
          </ul>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped lang="scss">
.health {
  display: grid;
  gap: 18px;
}

.profile {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  padding: 20px 22px;
  flex-wrap: wrap;
}

.profile-id {
  display: flex;
  align-items: center;
  gap: 14px;

  .avatar {
    display: grid;
    place-items: center;
    width: 52px;
    height: 52px;
    border-radius: var(--radius-pill);
    background: var(--brand);
    color: var(--on-brand);
    font-size: 22px;
    font-weight: 700;
  }

  h1 {
    font-size: 20px;
    font-weight: 700;

    em {
      margin-left: 10px;
      font-style: normal;
      font-size: 12.5px;
      font-weight: 400;
      color: var(--ink-3);
    }
  }
}

.profile-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
}

.profile-side {
  display: flex;
  align-items: center;
  gap: 18px;
}

.profile-history {
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.7;

  strong {
    margin-right: 6px;
    color: var(--ink-2);
    font-weight: 600;
  }
}

.vitals {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
}

.vital {
  display: grid;
  gap: 3px;
  padding: 14px 16px;

  &.watch {
    border-color: var(--brand-line);
  }
}

.vital-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: var(--ink-3);
  font-size: 12px;

  .state {
    padding: 0 6px;
    border-radius: var(--radius-chip);
    background: var(--trade-tint);
    color: var(--trade);
    font-size: 10.5px;
    font-weight: 700;
  }
}

.vital-value {
  display: flex;
  align-items: baseline;
  gap: 4px;

  .num {
    font-size: 26px;
    font-weight: 700;
    letter-spacing: -0.03em;
  }

  em {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.vital-delta {
  display: flex;
  align-items: center;
  gap: 5px;
  color: var(--ink-2);
  font-size: 11.5px;

  :deep(svg) {
    color: var(--brand);
    flex: none;
  }
}

.vital-note {
  color: var(--ink-3);
  font-size: 11px;
  display: none;
}

.cols {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 18px;
  align-items: start;
}

.col-main,
.col-side {
  display: grid;
  gap: 18px;
  min-width: 0;
}

.block {
  padding: 18px 20px;
}

.block-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 14px;

  h2 {
    font-size: 17px;
    font-weight: 700;
  }
}

.block-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--brand);
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;

  &:hover {
    gap: 8px;
  }
}

.block-sub {
  color: var(--ink-3);
  font-size: 12px;
}

.tabs {
  display: flex;
  gap: 4px;

  button {
    padding: 4px 12px;
    border: 1px solid var(--line);
    border-radius: var(--radius-pill);
    background: var(--surface-2);
    color: var(--ink-2);
    font-size: 12.5px;
    cursor: pointer;

    &.on {
      background: var(--brand);
      border-color: var(--brand);
      color: var(--on-brand);
      font-weight: 600;
    }
  }
}

.block-foot {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  color: var(--ink-3);
  font-size: 11.5px;

  :deep(svg) {
    color: var(--ink-3);
    flex: none;
  }
}

.exam {
  display: grid;
  gap: 10px;
}

.exam-item {
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-left: 3px solid var(--trade);
  border-radius: var(--radius-md);
  background: var(--surface-2);
}

.exam-top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
}

.exam-name {
  font-size: 14px;
  font-weight: 600;

  em {
    margin-left: 6px;
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.exam-value {
  display: flex;
  align-items: baseline;
  gap: 5px;

  .num {
    font-size: 18px;
    font-weight: 700;
  }

  i {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11px;
  }

  small {
    color: var(--ink-3);
    font-size: 11px;
  }

  &.high .num,
  &.low .num {
    color: var(--trade);
  }
}

.exam-read {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin-top: 10px;

  dt {
    color: var(--ink-3);
    font-size: 11px;
  }

  dd {
    margin: 1px 0 0;
    font-size: 12.5px;
    color: var(--ink-2);
    line-height: 1.55;
  }
}

.exam-normal {
  margin-top: 14px;
}

.fold {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 0;
  border: 0;
  background: none;
  color: var(--ink-2);
  font-size: 12.5px;
  cursor: pointer;

  :deep(svg):first-child {
    color: var(--brand);
  }

  &:hover {
    color: var(--brand);
  }
}

.normal-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;

  li {
    display: flex;
    align-items: baseline;
    gap: 4px;
    padding: 5px 10px;
    border-radius: var(--radius-chip);
    background: var(--surface-2);
    font-size: 12px;
    color: var(--ink-2);

    b {
      font-weight: 700;
      color: var(--ink);
    }

    i {
      font-style: normal;
      color: var(--ink-3);
      font-size: 10.5px;
    }
  }
}

.plan {
  display: grid;
  gap: 8px;
}

.plan-group {
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  overflow: hidden;

  &.open {
    border-color: var(--brand-line);
  }

  > button {
    display: flex;
    align-items: center;
    gap: 10px;
    width: 100%;
    padding: 11px 14px;
    border: 0;
    background: none;
    text-align: left;
    cursor: pointer;

    strong {
      font-size: 14px;
    }

    em {
      margin-left: auto;
      font-style: normal;
      color: var(--ink-3);
      font-size: 11.5px;
    }
  }

  .plan-icon {
    display: grid;
    place-items: center;
    width: 28px;
    height: 28px;
    border-radius: var(--radius-sm);
    background: var(--brand-tint);
    color: var(--brand);
  }
}

.plan-items {
  display: grid;
  gap: 6px;
  padding: 0 14px 14px 52px;
  color: var(--ink-2);
  font-size: 12.5px;
  line-height: 1.6;

  li {
    list-style: disc;
    color: var(--ink-3);
  }

  li::marker {
    color: var(--brand);
  }
}

.drop-enter-active,
.drop-leave-active {
  transition: opacity 0.2s;
}

.drop-enter-from,
.drop-leave-to {
  opacity: 0;
}

.side-kits {
  display: grid;
  gap: 12px;
  margin-bottom: 12px;
}

.btn.block {
  width: 100%;
}

.reports {
  display: grid;
  gap: 14px;

  li {
    padding-bottom: 12px;
    border-bottom: 1px solid var(--line);

    &:last-child {
      border-bottom: 0;
      padding-bottom: 0;
    }
  }
}

.report-link {
  display: grid;
  gap: 2px;

  &:hover .report-hosp,
  &:hover .report-date {
    color: var(--brand);
  }

  &:hover .report-go {
    gap: 8px;
  }
}

.report-go {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-top: 6px;
  color: var(--brand);
  font-size: 12px;
  font-weight: 600;
  transition: gap 0.2s var(--ease);
}

.report-date {
  font-size: 13px;
  font-weight: 700;
}

.report-hosp {
  color: var(--ink-2);
  font-size: 12px;
}

.report-meta {
  display: flex;
  gap: 10px;
  color: var(--ink-3);
  font-size: 11.5px;

  em {
    font-style: normal;
    color: var(--brand);

    &.bad {
      color: var(--trade);
    }
  }
}

.report-sum {
  margin-top: 4px;
  color: var(--ink-3);
  font-size: 11.5px;
  line-height: 1.6;
}

.remind ul {
  display: grid;
  gap: 10px;

  li {
    display: flex;
    align-items: flex-start;
    gap: 9px;
    color: var(--ink-2);
    font-size: 12.5px;

    :deep(svg) {
      color: var(--brand);
      flex: none;
      margin-top: 2px;
    }
  }
}

@media (max-width: 1080px) {
  .cols {
    grid-template-columns: 1fr;
  }

  .vitals {
    grid-template-columns: repeat(3, 1fr);
  }
}

@media (max-width: 640px) {
  .vitals {
    grid-template-columns: repeat(2, 1fr);
  }

  .exam-read {
    grid-template-columns: 1fr;
  }

  .profile-side {
    width: 100%;
    justify-content: space-between;
  }
}
</style>
