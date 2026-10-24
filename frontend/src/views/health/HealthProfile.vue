<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import Icon from '@/components/Icon.vue';
import BaseChart from '@/components/Charts/BaseChart.vue';
import * as api from '@/api/health';
import { errorMessage } from '@/api/http';
import type { CarePlan, ExamReportCard, ExamReportDetail, HealthProfile, VitalCard, VitalRecord, VitalTrend, VitalType } from '@/types/health';
import { useUserStore } from '@/stores/user';
const user = useUserStore();
const profile = ref<HealthProfile | null>(null), plan = ref<CarePlan | null>(null);
const cards = ref<VitalCard[]>([]), reports = ref<ExamReportCard[]>([]), records = ref<VitalRecord[]>([]);
const latest = ref<ExamReportDetail | null>(null), trend = ref<VitalTrend | null>(null);
const busy = reactive<Record<string, boolean>>({}), errors = reactive<Record<string, string>>({});
const recordPage = ref(1), recordTotal = ref(0), reportPage = ref(1), reportTotal = ref(0);
async function run(key: string, action: () => Promise<void>) {
  busy[key] = true; errors[key] = '';
  try { await action(); } catch (e) { errors[key] = errorMessage(e); } finally { busy[key] = false; }
}
const loadProfile = () => run('profile', async () => { profile.value = await api.getHealthProfile(); });
const loadCards = () => run('cards', async () => { cards.value = (await api.getVitalCards()).records; });
const loadPlan = () => run('plan', async () => { plan.value = await api.getActiveCarePlan(); });
const loadReports = () => run('reports', async () => { const p = await api.getExamReports(reportPage.value, 5); reports.value = p.records; reportTotal.value = p.total; });
const loadLatest = () => run('latest', async () => { const p = await api.getExamReports(1, 1); latest.value = p.records[0] ? await api.getExamReport(p.records[0].id) : null; });
const loadRecords = () => run('records', async () => { const p = await api.getVitalRecords({ page: recordPage.value, pageSize: 10 }); records.value = p.records; recordTotal.value = p.total; });
const vitalTabs: { key: VitalType; label: string; unit: string }[] = [
  { key: 'blood_pressure', label: '血压', unit: 'mmHg' }, { key: 'blood_sugar', label: '血糖', unit: 'mmol/L' },
  { key: 'weight', label: '体重', unit: 'kg' }, { key: 'sleep', label: '睡眠', unit: '小时' }, { key: 'heart_rate', label: '心率', unit: '次/分' },
];
const seriesKey = ref<VitalType>('blood_pressure');
let trendRequest = 0;
async function loadTrend() {
  const request = ++trendRequest; busy.trend = true; errors.trend = ''; trend.value = null;
  try { const result = await api.getVitalTrend(seriesKey.value); if (request === trendRequest) trend.value = result; }
  catch (e) { if (request === trendRequest) errors.trend = errorMessage(e); }
  finally { if (request === trendRequest) busy.trend = false; }
}
watch(seriesKey, loadTrend);
onMounted(() => { void Promise.all([loadProfile(), loadCards(), loadPlan(), loadReports(), loadLatest(), loadRecords(), loadTrend()]); });
const abnormal = computed(() => latest.value?.items.filter(i => i.abnormalFlag !== 'normal') ?? []);
const normal = computed(() => latest.value?.items.filter(i => i.abnormalFlag === 'normal') ?? []);
const showNormal = ref(false), planOpen = ref('');
const flagLabel = { normal: '正常', high: '偏高', low: '偏低', critical: '危急' };
function css(name: string) { return getComputedStyle(document.documentElement).getPropertyValue(name).trim(); }
const chartOption = computed(() => {
  void user.theme;
  const points = trend.value?.points ?? [];
  const series = (name: string, second = false) => ({ name, type: 'line', connectNulls: false, symbolSize: 5,
    data: points.map(p => second ? (p.value2 == null ? null : Number(p.value2)) : Number(p.value1)),
    lineStyle: { width: 2, color: css(second ? '--chart-3' : '--chart-1') } });
  return { grid: { left: 50, right: 18, top: 30, bottom: 40 }, tooltip: { trigger: 'axis' }, legend: { textStyle: { color: css('--ink-2') } },
    xAxis: { type: 'category', data: points.map(p => p.measuredAt), axisLabel: { color: css('--ink-2'), formatter: (v: string) => v.slice(5, 16) } },
    yAxis: { type: 'value', scale: true, name: trend.value?.unit, axisLabel: { color: css('--ink-2') }, splitLine: { lineStyle: { color: css('--line'), type: 'dashed' } } },
    series: seriesKey.value === 'blood_pressure' ? [series('收缩压'), series('舒张压', true)] : [series(vitalTabs.find(t => t.key === seriesKey.value)?.label ?? '')] };
});
function delta(v: VitalCard) {
  const signed = (n: string) => (Number(n) > 0 ? '+' : '') + Number(n);
  return v.delta1 == null ? '暂无对比' : signed(v.delta1) + (v.delta2 == null ? '' : ' / ' + signed(v.delta2));
}
const editProfile = ref(false);
const profileForm = reactive({ gender: 0, heightCm: '', targetWeightKg: '', bloodType: '', allergies: '', chronic: '', medical: '' });
function openProfile() {
  const p = profile.value;
  Object.assign(profileForm, { gender: p?.gender ?? 0, heightCm: p?.heightCm ?? '', targetWeightKg: p?.targetWeightKg ?? '', bloodType: p?.bloodType ?? '',
    allergies: p?.allergyHistory?.join('\n') ?? '', chronic: p?.chronicDisease?.join('\n') ?? '', medical: p?.medicalHistory?.join('\n') ?? '' });
  errors.saveProfile = ''; editProfile.value = true;
}
function history(value: string) {
  const items = value.split(/\n/).map(s => s.trim()).filter(Boolean);
  if (items.length > 50 || items.some(s => s.length > 64)) throw new Error('每类病史最多 50 项，每项最多 64 字');
  return items;
}
const saveProfile = () => run('saveProfile', async () => {
  const body = { gender: profileForm.gender, heightCm: profileForm.heightCm || null, targetWeightKg: profileForm.targetWeightKg || null,
    bloodType: profileForm.bloodType || null, allergyHistory: history(profileForm.allergies), chronicDisease: history(profileForm.chronic), medicalHistory: history(profileForm.medical) };
  profile.value = await (profile.value ? api.updateHealthProfile(body) : api.createHealthProfile(body)); editProfile.value = false;
});
const vitalOpen = ref(false);
const vitalForm = reactive({ type: 'blood_pressure' as VitalType, value1: '', value2: '', measuredAt: '', remark: '' });
function openVital() {
  const d = new Date(); d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  Object.assign(vitalForm, { value1: '', value2: '', measuredAt: d.toISOString().slice(0, 16), remark: '' });
  errors.saveVital = ''; vitalOpen.value = true;
}
const saveVital = () => run('saveVital', async () => {
  await api.createVitalRecord({ type: vitalForm.type, value1: String(vitalForm.value1), value2: vitalForm.type === 'blood_pressure' ? String(vitalForm.value2) : null,
    unit: vitalTabs.find(t => t.key === vitalForm.type)!.unit, measuredAt: vitalForm.measuredAt.replace('T', ' ') + ':00', source: 'manual', remark: vitalForm.remark });
  vitalOpen.value = false; recordPage.value = 1; await Promise.all([loadCards(), loadTrend(), loadRecords(), loadProfile()]);
});
async function removeRecord(id: string) {
  if (!window.confirm('确认删除这条体征记录？')) return;
  await run('deleteRecord', async () => { await api.deleteVitalRecord(id); if (records.value.length === 1 && recordPage.value > 1) recordPage.value--; await Promise.all([loadCards(), loadTrend(), loadRecords(), loadProfile()]); });
}
</script>

<template>
  <div class="container health">
    <section class="profile card">
      <p v-if="busy.profile" role="status">正在加载健康档案…</p>
      <p v-else-if="errors.profile" role="alert">{{ errors.profile }} <button class="btn ghost sm" @click="loadProfile">重试</button></p>
      <template v-else>
        <div class="profile-id"><span class="avatar">{{ (user.nickname || '我').slice(0, 1) }}</span><div>
          <h1>{{ user.nickname || '我的健康档案' }}<em v-if="profile">{{ profile.age == null ? '年龄未填写' : profile.age + ' 岁' }} · {{ ['未知', '男', '女'][profile.gender ?? 0] }} · {{ profile.bloodType || '血型未填写' }}</em></h1>
          <p v-if="profile" class="profile-chips"><span class="chip">身高 {{ profile.heightCm ?? '—' }} cm</span><span class="chip tag-jade">体质 {{ profile.mainConstitution || '尚未判定' }}</span><span class="chip">当前体重 {{ profile.currentWeightKg ?? '—' }} kg</span><span class="chip">档案更新 {{ profile.updatedAt }}</span></p>
          <p v-else class="block-sub">尚未建档，请先创建健康档案后记录体征与体检报告。</p>
        </div></div>
        <div class="profile-side"><div v-if="profile" class="profile-history"><p><strong>过敏史</strong>{{ profile.allergyHistory?.join('、') || '未记录' }}</p><p><strong>慢性病史</strong>{{ profile.chronicDisease?.join('、') || '未记录' }}</p><p><strong>既往病史</strong>{{ profile.medicalHistory?.join('、') || '未记录' }}</p></div><button class="btn ghost sm" @click="openProfile">{{ profile ? '编辑档案' : '创建档案' }}</button><RouterLink to="/ai/tongue" class="btn ghost sm">更新体质自评</RouterLink></div>
      </template>
    </section>
    <form v-if="editProfile" class="card block health-form" @submit.prevent="saveProfile">
      <h2>{{ profile ? '编辑健康档案' : '创建健康档案' }}</h2>
      <label>性别<select v-model.number="profileForm.gender"><option :value="0">未知</option><option :value="1">男</option><option :value="2">女</option></select></label>
      <label>身高（cm）<input v-model="profileForm.heightCm" type="number" min="30" max="250" step="0.1" /></label>
      <label>目标体重（kg）<input v-model="profileForm.targetWeightKg" type="number" min="10" max="500" step="0.01" /></label>
      <label>血型<select v-model="profileForm.bloodType"><option value="">未填写 / 保留原值</option><option v-for="b in ['A', 'B', 'AB', 'O']" :key="b">{{ b }}</option></select></label>
      <label>过敏史（每行一项）<textarea v-model="profileForm.allergies" rows="3" /></label><label>慢性病史（每行一项）<textarea v-model="profileForm.chronic" rows="3" /></label><label>既往病史（每行一项）<textarea v-model="profileForm.medical" rows="3" /></label>
      <p class="block-sub">数值与血型留空保留原值；清空病史文本可清除该类病史。体质结果仅由分析流程生成。</p><p v-if="errors.saveProfile" role="alert">{{ errors.saveProfile }}</p>
      <div><button class="btn sm" :disabled="busy.saveProfile">{{ busy.saveProfile ? '保存中…' : '保存档案' }}</button> <button type="button" class="btn ghost sm" :disabled="busy.saveProfile" @click="editProfile = false">取消</button></div>
    </form>
    <p v-if="busy.cards" role="status">正在加载体征…</p><p v-else-if="errors.cards" role="alert">{{ errors.cards }} <button class="btn ghost sm" @click="loadCards">重试</button></p>
    <section v-else class="vitals"><article v-for="v in cards" :key="v.type" class="vital card" :class="v.abnormalState || ''"><p class="vital-label">{{ v.label }}<span v-if="v.value1 != null && v.abnormalState && v.abnormalState !== 'normal'" class="state">{{ v.abnormalState === 'watch' ? '关注' : '异常' }}</span></p><p class="vital-value"><span class="num">{{ v.displayValue || '—' }}</span><em>{{ v.unit }}</em></p><p class="vital-delta"><Icon v-if="v.trend" :name="v.trend === 'up' ? 'trend-up' : v.trend === 'down' ? 'trend-down' : 'pulse'" :size="13" /><span>{{ v.value1 == null ? '暂无记录' : delta(v) }}</span></p><p class="block-sub">{{ v.measuredAt || '' }} {{ v.note || '' }}</p></article></section>
    <div class="cols"><div class="col-main">
      <section class="block card"><header class="block-head"><h2>近 14 天趋势</h2><button class="btn ghost sm" :disabled="!profile || profile.status !== 'active'" @click="openVital">记录体征</button><div class="tabs"><button v-for="t in vitalTabs" :key="t.key" :class="{ on: seriesKey === t.key }" @click="seriesKey = t.key">{{ t.label }}</button></div></header>
        <p v-if="busy.trend" role="status">正在加载趋势…</p><p v-else-if="errors.trend" role="alert">{{ errors.trend }} <button class="btn ghost sm" @click="loadTrend">重试</button></p><BaseChart v-else-if="trend?.points.length" :option="chartOption" height="276px" /><p v-else class="block-sub">近 14 天暂无该类型的记录。</p><p class="block-foot"><Icon name="warning-circle" :size="14" />数据来自本人实际体征记录，仅供健康管理参考，不构成诊断。</p>
      </section>
      <form v-if="vitalOpen" class="block card health-form" @submit.prevent="saveVital"><h2>手动记录体征</h2><label>类型<select v-model="vitalForm.type"><option v-for="t in vitalTabs" :key="t.key" :value="t.key">{{ t.label }}（{{ t.unit }}）</option></select></label><label>{{ vitalForm.type === 'blood_pressure' ? '收缩压' : '测量值' }}<input v-model="vitalForm.value1" required type="number" min="0" step="any" /></label><label v-if="vitalForm.type === 'blood_pressure'">舒张压<input v-model="vitalForm.value2" required type="number" min="0" step="any" /></label><label>测量时间<input v-model="vitalForm.measuredAt" required type="datetime-local" /></label><label>备注<input v-model="vitalForm.remark" maxlength="255" /></label><p v-if="errors.saveVital" role="alert">{{ errors.saveVital }}</p><div><button class="btn sm" :disabled="busy.saveVital">{{ busy.saveVital ? '保存中…' : '保存记录' }}</button> <button type="button" class="btn ghost sm" :disabled="busy.saveVital" @click="vitalOpen = false">取消</button></div></form>
      <section class="block card"><header class="block-head"><h2>体征明细</h2><button class="btn ghost sm" :disabled="busy.records" @click="loadRecords">刷新</button></header><p v-if="busy.records" role="status">加载中…</p><p v-else-if="errors.records" role="alert">{{ errors.records }}</p><p v-else-if="!records.length" class="block-sub">暂无体征记录。</p><ul v-else class="reports"><li v-for="r in records" :key="r.id"><div class="block-head"><span>{{ r.label }} <b class="num">{{ r.displayValue }}</b> {{ r.unit }}</span><button class="btn ghost sm" :disabled="busy.deleteRecord" @click="removeRecord(r.id)">删除</button></div><p class="block-sub">{{ r.measuredAt }} · {{ r.source }} · {{ r.remark || '无备注' }}</p></li></ul><p v-if="errors.deleteRecord" role="alert">{{ errors.deleteRecord }}</p><div class="pager"><button class="btn ghost sm" :disabled="recordPage === 1 || busy.records" @click="recordPage--; loadRecords()">上一页</button><span>{{ recordPage }} / {{ Math.max(1, Math.ceil(recordTotal / 10)) }}</span><button class="btn ghost sm" :disabled="recordPage * 10 >= recordTotal || busy.records" @click="recordPage++; loadRecords()">下一页</button></div></section>
      <section class="block card"><header class="block-head"><h2>最新体检异常项</h2><RouterLink v-if="latest" :to="'/health/report/' + latest.id" class="block-link">查看完整报告 <Icon name="arrow-right" :size="13" /></RouterLink></header><p v-if="busy.latest" role="status">加载中…</p><p v-else-if="errors.latest" role="alert">{{ errors.latest }} <button class="btn ghost sm" @click="loadLatest">重试</button></p><p v-else-if="!latest" class="block-sub">暂无体检报告。</p><template v-else><p class="block-sub">{{ latest.hospital || '机构未填写' }} · {{ latest.reportDate }} · 共 {{ latest.itemCount }} 项，{{ latest.abnormalCount }} 项异常</p><ul class="exam"><li v-for="item in abnormal" :key="item.id" class="exam-item"><div class="exam-top"><p class="exam-name">{{ item.itemName }}<em>{{ item.shortName }}</em></p><p class="exam-value" :class="item.abnormalFlag"><span class="num">{{ item.itemValue }}</span><i>{{ item.unit }}</i><small>参考 {{ item.refText || '未提供' }} · {{ flagLabel[item.abnormalFlag] }}</small></p></div><dl class="exam-read"><div><dt>西医</dt><dd>{{ item.westernInterpretation || '未提供解读' }}</dd></div><div><dt>中医</dt><dd>{{ item.tcmInterpretation || '未提供解读' }}</dd></div></dl></li></ul><p v-if="!abnormal.length" class="block-sub">本报告暂无标记为异常的项目。</p><div class="exam-normal"><button class="fold" @click="showNormal = !showNormal">查看正常项目（{{ normal.length }}）</button><ul v-if="showNormal" class="normal-list"><li v-for="n in normal" :key="n.id"><span>{{ n.itemName }}</span><b>{{ n.itemValue }}</b><i>{{ n.unit }}</i></li></ul></div></template></section>
      <section class="block card"><header class="block-head"><h2>调理方案</h2><button class="btn ghost sm" :disabled="busy.plan" @click="loadPlan">刷新</button></header><p v-if="busy.plan" role="status">加载中…</p><p v-else-if="errors.plan" role="alert">{{ errors.plan }}</p><p v-else-if="!plan" class="block-sub">暂无生效方案，完成体质自评后可生成方案。</p><template v-else><p>{{ plan.title }}</p><p class="block-sub">{{ plan.syndrome || plan.constitutionType }} · 生效 {{ plan.validFrom || '未设置' }} · 创建 {{ plan.createdAt }}</p><p class="block-sub">{{ plan.summary }}</p><div class="plan"><section v-for="g in plan.adviceGroups" :key="g.groupCode" class="plan-group" :class="{ open: planOpen === g.groupCode }"><button @click="planOpen = planOpen === g.groupCode ? '' : g.groupCode"><span class="plan-icon"><Icon :name="g.icon || 'list-checks'" :size="17" /></span><strong>{{ g.groupTitle }}</strong><em>{{ g.content.length }} 条</em><Icon :name="planOpen === g.groupCode ? 'caret-down' : 'caret-right'" :size="12" /></button><ul v-if="planOpen === g.groupCode" class="plan-items"><li v-for="(line, idx) in g.content" :key="idx">{{ line }}</li><li v-if="g.evidence">依据：{{ g.evidence }}</li></ul></section></div></template></section>
    </div><aside class="col-side">
      <section class="block card"><header class="block-head"><h2>方案对应商品</h2></header><p v-if="busy.plan" role="status">加载中…</p><p v-else-if="errors.plan" class="block-sub">方案加载失败，暂无商品信息。</p><p v-else-if="!plan?.products.length" class="block-sub">当前方案暂无关联商品。</p><ul v-else class="reports"><li v-for="p in plan.products" :key="p.productId + ':' + p.skuId"><RouterLink :to="'/shop/product/' + p.productId">{{ p.name || '商品信息暂不可用' }}</RouterLink><p class="block-sub">{{ p.reason }}</p><p>{{ p.price == null ? '价格暂不可用' : '¥' + p.price }} · {{ p.offShelf === true ? '已下架' : p.offShelf == null ? '销售状态未知' : '在售' }}</p></li></ul></section>
      <section class="block card"><header class="block-head"><h2>报告历史</h2><RouterLink v-if="profile?.status === 'active'" class="btn ghost sm" to="/health/report/new">录入报告</RouterLink></header><p v-if="busy.reports" role="status">加载中…</p><p v-else-if="errors.reports" role="alert">{{ errors.reports }} <button class="btn ghost sm" @click="loadReports">重试</button></p><p v-else-if="!reports.length" class="block-sub">暂无报告。</p><ul v-else class="reports"><li v-for="r in reports" :key="r.id"><RouterLink :to="'/health/report/' + r.id" class="report-link"><p class="report-date">{{ r.reportDate }}</p><p class="report-hosp">{{ r.hospital || '机构未填写' }}</p><p class="report-meta"><span>{{ r.itemCount }} 项</span><em :class="{ bad: r.abnormalCount > 0 }">{{ r.abnormalCount }} 项异常</em></p><p class="report-sum">{{ r.summary || '暂无摘要' }}</p><span class="report-go">报告详情 <Icon name="arrow-right" :size="12" /></span></RouterLink></li></ul><div class="pager"><button class="btn ghost sm" :disabled="reportPage === 1 || busy.reports" @click="reportPage--; loadReports()">上一页</button><span>{{ reportPage }}</span><button class="btn ghost sm" :disabled="reportPage * 5 >= reportTotal || busy.reports" @click="reportPage++; loadReports()">下一页</button></div></section>
    </aside></div>
  </div>
</template>

<style scoped lang="scss">
.health-form { display: grid; gap: 12px; label { display: grid; gap: 5px; font-size: 13px; } input, select, textarea { width: 100%; padding: 8px 10px; background: var(--surface-2); color: var(--ink); border: 1px solid var(--line); border-radius: var(--radius-sm); } }
.pager { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-top: 14px; font-size: 12px; }
.exam-value.critical .num, [role="alert"] { color: var(--trade); }
.tabs { flex-wrap: wrap; }
.profile-side { flex-wrap: wrap; }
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
