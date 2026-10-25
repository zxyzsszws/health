<script setup lang="ts">
/**
 * 健康概览（`/health`）。
 *
 * <p>只做「一眼看到现状 + 去哪继续」：档案摘要、5 个体征卡片、近 14 天趋势、最新体检异常、
 * 生效方案摘要。每块都链到对应的子页面，避免概览页自己变成第二个长页。
 */
import { computed, onMounted, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import BaseChart from '@/components/Charts/BaseChart.vue';
import * as api from '@/api/health';
import { errorMessage } from '@/api/http';
import type { CarePlan, ExamReportCard, HealthProfile, VitalCard, VitalTrend, VitalType } from '@/types/health';
import { useUserStore } from '@/stores/user';

const user = useUserStore();

const profile = ref<HealthProfile | null>(null);
const cards = ref<VitalCard[]>([]);
const trend = ref<VitalTrend | null>(null);
const plan = ref<CarePlan | null>(null);
const latestReport = ref<ExamReportCard | null>(null);
const loading = ref(true);
const error = ref('');

const vitalTabs: { key: VitalType; label: string; unit: string }[] = [
  { key: 'blood_pressure', label: '血压', unit: 'mmHg' },
  { key: 'blood_sugar', label: '血糖', unit: 'mmol/L' },
  { key: 'weight', label: '体重', unit: 'kg' },
  { key: 'sleep', label: '睡眠', unit: '小时' },
  { key: 'heart_rate', label: '心率', unit: '次/分' },
];
const seriesKey = ref<VitalType>('blood_pressure');
const trendError = ref('');

async function loadTrend() {
  trendError.value = '';
  trend.value = null;
  try {
    trend.value = await api.getVitalTrend(seriesKey.value);
  } catch (e) {
    trendError.value = errorMessage(e);
  }
}

async function load() {
  loading.value = true;
  error.value = '';
  const results = await Promise.allSettled([
    api.getHealthProfile(),
    api.getVitalCards(),
    api.getActiveCarePlan(),
    api.getExamReports(1, 1),
  ]);
  if (results[0].status === 'fulfilled') profile.value = results[0].value;
  if (results[1].status === 'fulfilled') cards.value = results[1].value.records;
  if (results[2].status === 'fulfilled') plan.value = results[2].value;
  if (results[3].status === 'fulfilled') latestReport.value = results[3].value.records[0] ?? null;
  const failure = results.find((r) => r.status === 'rejected');
  error.value = failure?.status === 'rejected' ? errorMessage(failure.reason) : '';
  loading.value = false;
  await loadTrend();
}

onMounted(load);

const active = computed(() => profile.value?.status === 'active');
const abnormalReport = computed(() => (latestReport.value?.abnormalCount ?? 0) > 0);

function delta(v: VitalCard) {
  const signed = (n: string) => (Number(n) > 0 ? '+' : '') + Number(n);
  return v.delta1 == null ? '暂无对比' : signed(v.delta1) + (v.delta2 == null ? '' : ' / ' + signed(v.delta2));
}

function css(name: string) {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

const chartOption = computed(() => {
  void user.theme;
  const points = trend.value?.points ?? [];
  const line = (name: string, second = false) => ({
    name,
    type: 'line',
    connectNulls: false,
    symbolSize: 4,
    data: points.map((p) => (second ? (p.value2 == null ? null : Number(p.value2)) : Number(p.value1))),
    lineStyle: { width: 2, color: css(second ? '--chart-3' : '--chart-1') },
  });
  return {
    grid: { left: 46, right: 16, top: 24, bottom: 34 },
    tooltip: { trigger: 'axis' },
    legend: { textStyle: { color: css('--ink-2') } },
    xAxis: {
      type: 'category',
      data: points.map((p) => p.measuredAt),
      axisLabel: { color: css('--ink-2'), formatter: (v: string) => v.slice(5, 16) },
    },
    yAxis: {
      type: 'value',
      scale: true,
      name: trend.value?.unit,
      axisLabel: { color: css('--ink-2') },
      splitLine: { lineStyle: { color: css('--line'), type: 'dashed' } },
    },
    series:
      seriesKey.value === 'blood_pressure'
        ? [line('收缩压'), line('舒张压', true)]
        : [line(vitalTabs.find((t) => t.key === seriesKey.value)?.label ?? '')],
  };
});
</script>

<template>
  <div class="ov">
    <p v-if="loading" class="card note-card" role="status">正在加载健康数据…</p>
    <p v-else-if="error" class="card note-card err" role="alert">
      <Icon name="warning-circle" :size="15" />{{ error }}
      <button class="btn ghost sm" type="button" @click="load">重试</button>
    </p>

    <section class="card summary">
      <div class="sum-id">
        <span class="avatar">{{ (user.nickname || '我').slice(0, 1) }}</span>
        <div class="sum-main">
          <h2>{{ user.nickname || '我的健康档案' }}</h2>
          <p v-if="profile" class="meta">
            {{ profile.age == null ? '年龄未填写' : `${profile.age} 岁` }} ·
            {{ ['未知', '男', '女'][profile.gender ?? 0] }} · {{ profile.bloodType || '血型未填写' }}
          </p>
          <p v-else class="meta">尚未建档，创建后可记录体征与体检报告。</p>
          <p v-if="profile" class="chips">
            <span class="chip">身高 {{ profile.heightCm ?? '—' }} cm</span>
            <span class="chip">当前体重 {{ profile.currentWeightKg ?? '—' }} kg</span>
            <span class="chip tag-jade">体质 {{ profile.mainConstitution || '尚未判定' }}</span>
          </p>
        </div>
      </div>
      <div class="sum-acts">
        <RouterLink :to="profile ? '/health/profile' : '/health/profile'" class="btn primary sm">
          {{ profile ? '维护档案' : '创建档案' }}
        </RouterLink>
        <RouterLink to="/health/assessment" class="btn ghost sm">体质自评</RouterLink>
      </div>
    </section>

    <section class="vitals">
      <RouterLink v-for="v in cards" :key="v.type" to="/health/vitals" class="vital card" :class="v.abnormalState || ''">
        <p class="vital-label">
          {{ v.label }}
          <span v-if="v.value1 != null && v.abnormalState && v.abnormalState !== 'normal'" class="state">
            {{ v.abnormalState === 'watch' ? '关注' : '异常' }}
          </span>
        </p>
        <p class="vital-value"><span class="num">{{ v.displayValue || '—' }}</span><em>{{ v.unit }}</em></p>
        <p class="vital-delta">
          <Icon v-if="v.trend" :name="v.trend === 'up' ? 'trend-up' : v.trend === 'down' ? 'trend-down' : 'pulse'" :size="13" />
          <span>{{ v.value1 == null ? '暂无记录' : delta(v) }}</span>
        </p>
        <p class="vital-when">{{ v.measuredAt || '未记录' }}</p>
      </RouterLink>
      <RouterLink to="/health/vitals" class="vital card add">
        <Icon name="plus" :size="20" />
        <span>记录体征</span>
      </RouterLink>
    </section>

    <div class="cols">
      <section class="card block">
        <header class="block-head">
          <div>
            <h2>近 14 天趋势</h2>
            <p class="sub">数据来自本人实际体征记录</p>
          </div>
          <RouterLink to="/health/vitals" class="more">体征明细<Icon name="arrow-right" :size="13" /></RouterLink>
        </header>
        <div class="tabs" role="group" aria-label="趋势类型">
          <button
            v-for="t in vitalTabs"
            :key="t.key"
            type="button"
            :class="{ on: seriesKey === t.key }"
            @click="seriesKey = t.key; loadTrend()"
          >
            {{ t.label }}
          </button>
        </div>
        <p v-if="trendError" role="alert">{{ trendError }}</p>
        <BaseChart v-else-if="trend?.points.length" :option="chartOption" height="240px" />
        <p v-else class="sub">近 14 天暂无该类型的记录。</p>
      </section>

      <div class="side">
        <section class="card block">
          <header class="block-head">
            <h2>最新体检</h2>
            <RouterLink to="/health/reports" class="more">全部报告<Icon name="arrow-right" :size="13" /></RouterLink>
          </header>
          <p v-if="!latestReport" class="sub">暂无体检报告。</p>
          <template v-else>
            <p class="rep-date">{{ latestReport.reportDate }}</p>
            <p class="sub">{{ latestReport.hospital || '机构未填写' }}</p>
            <p class="rep-meta">
              共 {{ latestReport.itemCount }} 项 ·
              <em :class="{ bad: abnormalReport }">{{ latestReport.abnormalCount }} 项异常</em>
            </p>
            <RouterLink :to="`/health/reports/${latestReport.id}`" class="btn ghost sm wide">
              查看报告详情
            </RouterLink>
          </template>
        </section>

        <section class="card block">
          <header class="block-head">
            <h2>生效方案</h2>
            <RouterLink to="/health/plan" class="more">详情<Icon name="arrow-right" :size="13" /></RouterLink>
          </header>
          <p v-if="!plan" class="sub">暂无生效方案，完成体质自评后可生成。</p>
          <template v-else>
            <p class="plan-title">{{ plan.title }}</p>
            <p class="sub">{{ plan.syndrome || plan.constitutionType }} · 生效 {{ plan.validFrom || '未设置' }}</p>
            <p class="sub">{{ plan.adviceGroups.length }} 组建议 · {{ plan.products.length }} 件关联商品</p>
            <RouterLink to="/health/plan" class="btn ghost sm wide">查看调理方案</RouterLink>
          </template>
        </section>
      </div>
    </div>

    <p v-if="!active && profile" class="card note-card">
      <Icon name="warning-circle" :size="15" />
      档案当前不是生效状态，体征与报告的写入由服务端校验。
    </p>
  </div>
</template>

<style scoped lang="scss">
.ov {
  display: grid;
  gap: 16px;
}

.note-card {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 18px;
  color: var(--ink-3);
  font-size: 12.5px;

  &.err {
    color: var(--trade);
  }
}

.summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  flex-wrap: wrap;
  padding: 18px 20px;
}

.sum-id {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;

  .avatar {
    display: grid;
    place-items: center;
    flex: none;
    width: 48px;
    height: 48px;
    border-radius: var(--radius-pill);
    background: var(--brand);
    color: var(--on-brand);
    font-size: 20px;
    font-weight: 700;
  }

  h2 {
    font-size: 18px;
    font-weight: 700;
  }

  .meta {
    margin-top: 2px;
    color: var(--ink-3);
    font-size: 12.5px;
  }

  .chips {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    margin-top: 6px;
  }
}

.sum-acts {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.vitals {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr)) minmax(0, 0.8fr);
  gap: 12px;
}

.vital {
  display: grid;
  gap: 3px;
  padding: 13px 15px;
  color: inherit;

  &:hover {
    border-color: var(--brand-line);
  }

  &.watch {
    border-color: var(--brand-line);
  }

  &.add {
    place-content: center;
    justify-items: center;
    gap: 6px;
    border-style: dashed;
    color: var(--ink-3);
    font-size: 12.5px;

    &:hover {
      color: var(--brand);
    }
  }
}

.vital-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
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
    font-size: 24px;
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
    flex: none;
    color: var(--brand);
  }
}

.vital-when {
  color: var(--ink-3);
  font-size: 11px;
}

.cols {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 16px;
  align-items: start;
}

.side {
  display: grid;
  gap: 16px;
  min-width: 0;
}

.block {
  padding: 18px 20px;
  min-width: 0;
}

.block-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;

  h2 {
    font-size: 16px;
    font-weight: 700;
  }
}

.sub {
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.7;
}

.more {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex: none;
  color: var(--brand);
  font-size: 12.5px;

  &:hover {
    gap: 7px;
  }
}

.tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-bottom: 12px;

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

.rep-date {
  font-size: 15px;
  font-weight: 700;
}

.rep-meta {
  margin-top: 4px;
  color: var(--ink-3);
  font-size: 12px;

  em {
    font-style: normal;
    color: var(--brand);

    &.bad {
      color: var(--trade);
    }
  }
}

.plan-title {
  font-size: 14.5px;
  font-weight: 600;
}

.btn.wide {
  width: 100%;
  margin-top: 12px;
  justify-content: center;
}

@media (max-width: 1080px) {
  .vitals {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .cols {
    grid-template-columns: 1fr;
  }

  .side {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .vitals {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .side {
    grid-template-columns: 1fr;
  }
}
</style>
