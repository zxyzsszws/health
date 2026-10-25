<script setup lang="ts">
/**
 * 体征记录（`/health/vitals`）。
 *
 * <p>三块内容：最新卡片、近 14 天趋势、可翻页的历史明细。录入改成弹窗（原来在页面内展开
 * 一段表单，把整页往下顶），删除改成统一确认弹窗。
 */
import { computed, onMounted, reactive, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import BaseChart from '@/components/Charts/BaseChart.vue';
import AppModal from '@/components/AppModal.vue';
import * as api from '@/api/health';
import { errorMessage } from '@/api/http';
import { confirmAction } from '@/composables/useConfirm';
import type { HealthProfile, VitalCard, VitalRecord, VitalTrend, VitalType } from '@/types/health';
import { useUserStore } from '@/stores/user';

const user = useUserStore();

const vitalTabs: { key: VitalType; label: string; unit: string }[] = [
  { key: 'blood_pressure', label: '血压', unit: 'mmHg' },
  { key: 'blood_sugar', label: '血糖', unit: 'mmol/L' },
  { key: 'weight', label: '体重', unit: 'kg' },
  { key: 'sleep', label: '睡眠', unit: '小时' },
  { key: 'heart_rate', label: '心率', unit: '次/分' },
];

const profile = ref<HealthProfile | null>(null);
const cards = ref<VitalCard[]>([]);
const trend = ref<VitalTrend | null>(null);
const records = ref<VitalRecord[]>([]);
const recordPage = ref(1);
const recordTotal = ref(0);
const loading = ref(true);
const error = ref('');
const seriesKey = ref<VitalType>('blood_pressure');
const trendError = ref('');
const listBusy = ref(false);
const listError = ref('');
const deleting = ref('');

const canWrite = computed(() => profile.value?.status === 'active');

async function loadTrend() {
  trendError.value = '';
  trend.value = null;
  try {
    trend.value = await api.getVitalTrend(seriesKey.value);
  } catch (e) {
    trendError.value = errorMessage(e);
  }
}

async function loadRecords() {
  listBusy.value = true;
  listError.value = '';
  try {
    const page = await api.getVitalRecords({ page: recordPage.value, pageSize: 10 });
    records.value = page.records;
    recordTotal.value = page.total;
  } catch (e) {
    listError.value = errorMessage(e);
  } finally {
    listBusy.value = false;
  }
}

async function loadSummary() {
  const results = await Promise.allSettled([api.getHealthProfile(), api.getVitalCards()]);
  if (results[0].status === 'fulfilled') profile.value = results[0].value;
  if (results[1].status === 'fulfilled') cards.value = results[1].value.records;
  const failure = results.find((r) => r.status === 'rejected');
  error.value = failure?.status === 'rejected' ? errorMessage(failure.reason) : '';
}

async function load() {
  loading.value = true;
  await Promise.all([loadSummary(), loadRecords(), loadTrend()]);
  loading.value = false;
}

onMounted(load);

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
    grid: { left: 48, right: 18, top: 28, bottom: 38 },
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

/* ---------- 录入弹窗 ---------- */
const formOpen = ref(false);
const saving = ref(false);
const saveError = ref('');
const form = reactive({
  type: 'blood_pressure' as VitalType,
  value1: '',
  value2: '',
  measuredAt: '',
  remark: '',
});

function openForm(type?: VitalType) {
  const now = new Date();
  now.setMinutes(now.getMinutes() - now.getTimezoneOffset());
  Object.assign(form, {
    type: type ?? seriesKey.value,
    value1: '',
    value2: '',
    measuredAt: now.toISOString().slice(0, 16),
    remark: '',
  });
  saveError.value = '';
  formOpen.value = true;
}

async function save() {
  saving.value = true;
  saveError.value = '';
  try {
    await api.createVitalRecord({
      type: form.type,
      value1: String(form.value1),
      value2: form.type === 'blood_pressure' ? String(form.value2) : null,
      unit: vitalTabs.find((t) => t.key === form.type)!.unit,
      measuredAt: `${form.measuredAt.replace('T', ' ')}:00`,
      source: 'manual',
      remark: form.remark,
    });
    formOpen.value = false;
    recordPage.value = 1;
    seriesKey.value = form.type;
    await Promise.all([loadSummary(), loadRecords(), loadTrend()]);
  } catch (e) {
    saveError.value = errorMessage(e);
  } finally {
    saving.value = false;
  }
}

async function remove(record: VitalRecord) {
  const ok = await confirmAction({
    title: '删除这条体征记录？',
    body: `${record.label} ${record.displayValue} ${record.unit}`,
    detail: `记录时间 ${record.measuredAt}。删除后该次读数不再参与趋势统计，操作不可撤销。`,
    confirmText: '删除记录',
    danger: true,
  });
  if (!ok) return;
  deleting.value = record.id;
  listError.value = '';
  try {
    await api.deleteVitalRecord(record.id);
    if (records.value.length === 1 && recordPage.value > 1) recordPage.value -= 1;
    await Promise.all([loadSummary(), loadRecords(), loadTrend()]);
  } catch (e) {
    listError.value = errorMessage(e);
  } finally {
    deleting.value = '';
  }
}

function changePage(next: number) {
  recordPage.value = next;
  void loadRecords();
}
</script>

<template>
  <div class="vt">
    <p v-if="loading" class="card pad" role="status">正在加载体征数据…</p>
    <p v-else-if="error" class="card pad err" role="alert">
      <Icon name="warning-circle" :size="15" />{{ error }}
      <button class="btn ghost sm" type="button" @click="load">重试</button>
    </p>

    <section class="head">
      <div>
        <h2>体征记录</h2>
        <p class="sub">设备直连与自动同步尚未开放，以下读数由本人手工录入。</p>
      </div>
      <button class="btn primary sm" type="button" :disabled="!canWrite" :title="canWrite ? undefined : '需先建立生效中的健康档案'" @click="openForm()">
        <Icon name="plus" :size="14" />记录体征
      </button>
    </section>

    <p v-if="!canWrite && profile" class="card pad">
      <Icon name="warning-circle" :size="15" />档案当前不是生效状态，暂不能写入体征记录。
      <RouterLink to="/health/profile" class="btn ghost sm">去检查档案</RouterLink>
    </p>

    <section class="vitals">
      <article v-for="v in cards" :key="v.type" class="vital card" :class="v.abnormalState || ''">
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
        <p class="vital-when">{{ v.measuredAt || '未记录' }} · 共 {{ v.recordCount }} 条</p>
        <button class="btn ghost sm add-btn" type="button" :disabled="!canWrite" @click="openForm(v.type)">
          记录{{ v.label }}
        </button>
      </article>
    </section>

    <section class="card block">
      <header class="block-head">
        <div>
          <h2>近 14 天趋势</h2>
          <p class="sub">数据来自本人实际体征记录，仅供健康管理参考</p>
        </div>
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
      <BaseChart v-else-if="trend?.points.length" :option="chartOption" height="280px" />
      <p v-else class="sub">近 14 天暂无该类型的记录。</p>
    </section>

    <section class="card block">
      <header class="block-head">
        <div>
          <h2>历史明细</h2>
          <p class="sub">共 {{ recordTotal }} 条记录</p>
        </div>
        <button class="btn ghost sm" type="button" :disabled="listBusy" @click="loadRecords">刷新</button>
      </header>
      <p v-if="listBusy" role="status" class="sub">加载中…</p>
      <p v-else-if="listError" class="err" role="alert">{{ listError }}</p>
      <p v-else-if="!records.length" class="sub">暂无记录。</p>
      <ul v-else class="rows">
        <li v-for="r in records" :key="r.id" class="row">
          <div class="row-main">
            <p class="row-name">{{ r.label }} <b class="num">{{ r.displayValue }}</b> <em>{{ r.unit }}</em></p>
            <p class="sub">{{ r.measuredAt }} · {{ r.source }} · {{ r.remark || '无备注' }}</p>
          </div>
          <button class="lnk del" type="button" :disabled="deleting === r.id" @click="remove(r)">
            {{ deleting === r.id ? '删除中…' : '删除' }}
          </button>
        </li>
      </ul>
      <nav class="pager" aria-label="分页">
        <button class="btn ghost sm" type="button" :disabled="recordPage === 1 || listBusy" @click="changePage(recordPage - 1)">上一页</button>
        <span>{{ recordPage }} / {{ Math.max(1, Math.ceil(recordTotal / 10)) }}</span>
        <button class="btn ghost sm" type="button" :disabled="recordPage * 10 >= recordTotal || listBusy" @click="changePage(recordPage + 1)">下一页</button>
      </nav>
    </section>

    <AppModal
      :open="formOpen"
      title="记录体征"
      description="读数由本人手工填写；设备自动同步与预警尚未开放。"
      @close="formOpen = false"
    >
      <form class="vform" @submit.prevent="save">
        <label>类型
          <select v-model="form.type">
            <option v-for="t in vitalTabs" :key="t.key" :value="t.key">{{ t.label }}（{{ t.unit }}）</option>
          </select>
        </label>
        <label>{{ form.type === 'blood_pressure' ? '收缩压' : '测量值' }}
          <input v-model="form.value1" required type="number" min="0" step="any" />
        </label>
        <label v-if="form.type === 'blood_pressure'">舒张压
          <input v-model="form.value2" required type="number" min="0" step="any" />
        </label>
        <label>测量时间
          <input v-model="form.measuredAt" required type="datetime-local" />
        </label>
        <label>备注
          <input v-model="form.remark" maxlength="255" placeholder="可选，如服药后测量" />
        </label>
        <p v-if="saveError" class="err" role="alert">{{ saveError }}</p>
      </form>
      <template #footer>
        <button class="btn ghost sm" type="button" :disabled="saving" @click="formOpen = false">取消</button>
        <button class="btn primary sm" type="button" :disabled="saving" @click="save">
          {{ saving ? '保存中…' : '保存记录' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<style scoped lang="scss">
.vt {
  display: grid;
  /* 必须有显式列宽：auto 列会按最宽子元素的 max-content 撑开，窄屏时整页横向溢出 */
  grid-template-columns: minmax(0, 1fr);
  min-width: 0;
  gap: 16px;
}

.card.pad {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  padding: 14px 18px;
  color: var(--ink-3);
  font-size: 12.5px;

  &.err {
    color: var(--trade);
  }
}

.head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;

  h2 {
    font-size: 19px;
    font-weight: 700;
  }
}

.sub {
  margin-top: 2px;
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.7;
}

.vitals {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
}

.vital {
  display: grid;
  gap: 3px;
  padding: 13px 15px;

  &.watch {
    border-color: var(--brand-line);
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

.add-btn {
  margin-top: 8px;
  justify-self: start;
}

.block {
  padding: 18px 20px;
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

.rows {
  display: grid;
}

.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 12px 0;
  border-top: 1px solid var(--line);

  &:first-child {
    border-top: 0;
  }
}

.row-main {
  min-width: 0;
}

.row-name {
  font-size: 13.5px;

  b {
    font-size: 16px;
    font-weight: 700;
  }

  em {
    font-style: normal;
    color: var(--ink-3);
    font-size: 11.5px;
  }
}

.lnk {
  border: 0;
  background: none;
  color: var(--ink-2);
  font-size: 12.5px;
  cursor: pointer;

  &.del:hover {
    color: var(--trade);
  }

  &:disabled {
    color: var(--ink-3);
    cursor: default;
  }
}

.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 14px;
  color: var(--ink-3);
  font-size: 12px;
}

.err {
  color: var(--trade);
  font-size: 12.5px;
}

.vform {
  display: grid;
  gap: 12px;

  label {
    display: grid;
    gap: 5px;
    color: var(--ink-2);
    font-size: 13px;
  }

  input,
  select {
    width: 100%;
    padding: 8px 12px;
    border: 1px solid var(--line-2);
    border-radius: var(--radius-sm);
    background: var(--surface-2);
    color: var(--ink);
    font-size: 13.5px;
  }
}

@media (max-width: 1080px) {
  .vitals {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .vitals {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
