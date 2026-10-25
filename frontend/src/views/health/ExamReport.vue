<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import * as api from '@/api/health';
import { ApiError, errorMessage } from '@/api/http';
import { confirmAction } from '@/composables/useConfirm';
import type { ExamItem, ExamItemSaveRequest, ExamReportDetail, ExamReportSaveRequest } from '@/types/health';
const route = useRoute(), router = useRouter();
const id = computed(() => String(route.params.id ?? ''));
const isNew = computed(() => id.value === 'new');
const report = ref<ExamReportDetail | null>(null), previous = ref<ExamReportDetail | null>(null);
const loading = ref(false), loadError = ref(''), notFound = ref(false), editing = ref(false), saving = ref(false), deleting = ref(false), writeError = ref('');
const tab = ref<'all' | 'abn' | 'ok'>('abn'), open = ref<Record<string, boolean>>({});
const flags = { normal: '正常', high: '偏高', low: '偏低', critical: '危急' };
const items = computed(() => report.value?.items ?? []);
const abnormal = computed(() => items.value.filter(i => i.abnormalFlag !== 'normal'));
const normal = computed(() => items.value.filter(i => i.abnormalFlag === 'normal'));
const shown = computed(() => tab.value === 'abn' ? abnormal.value : tab.value === 'ok' ? normal.value : items.value);
const form = reactive<ExamReportSaveRequest>({ reportNo: '', hospital: '', reportDate: '', summary: '', conclusion: '', items: [] });
function addItem() {
  form.items.push({ itemName: '', shortName: '', itemValue: '', unit: '', refText: '', numericValue: null, refLow: null, refHigh: null, abnormalFlag: 'normal', itemGroup: '', westernInterpretation: '', tcmInterpretation: '' });
}
function startEdit() {
  const r = report.value;
  Object.assign(form, { reportNo: r?.reportNo ?? '', hospital: r?.hospital ?? '', reportDate: r?.reportDate ?? '', summary: r?.summary ?? '', conclusion: r?.conclusion ?? '',
    items: r ? r.items.map(({ id: _id, ...item }) => ({ ...item })) : [] });
  writeError.value = ''; editing.value = true;
}
let request = 0;
async function load() {
  const current = ++request; loading.value = true; loadError.value = ''; notFound.value = false;
  report.value = null; previous.value = null; editing.value = false; writeError.value = ''; tab.value = 'abn'; open.value = {}; compareOn.value = false;
  try {
    if (isNew.value) { startEdit(); return; }
    if (!/^\d+$/.test(id.value)) { notFound.value = true; return; }
    const result = await api.getExamReport(id.value);
    if (current === request) report.value = result;
  } catch (e) { if (current === request) { if (e instanceof ApiError && e.code === 3201) notFound.value = true; else loadError.value = errorMessage(e); } }
  finally { if (current === request) loading.value = false; }
}
async function save() {
  saving.value = true; writeError.value = '';
  try {
    const decimal = (value: string | null | undefined) => value == null || String(value).trim() === '' ? null : String(value);
    const payload: ExamReportSaveRequest = { ...form, items: form.items.map((item, index): ExamItemSaveRequest => ({ ...item,
      itemName: item.itemName.trim(), shortName: item.shortName.trim(), itemValue: item.itemValue.trim(),
      numericValue: decimal(item.numericValue), refLow: decimal(item.refLow), refHigh: decimal(item.refHigh), sortOrder: index })) };
    const result = await (isNew.value ? api.createExamReport(payload) : api.updateExamReport(id.value, payload));
    editing.value = false;
    if (isNew.value) await router.replace('/health/reports/' + result.id);
    else { report.value = result; previous.value = null; compareOn.value = false; }
  } catch (e) { writeError.value = errorMessage(e); } finally { saving.value = false; }
}
async function remove() {
  if (!report.value) return;
  const ok = await confirmAction({
    title: '删除这份体检报告？',
    body: `${report.value.hospital || '机构未填写'} · ${report.value.reportDate} · ${report.value.itemCount} 项指标`,
    detail: '报告与全部指标项会一并删除，操作不可撤销。如需留档，请先在体检机构原始报告上备份。',
    confirmText: '删除报告',
    danger: true,
  });
  if (!ok) return;
  deleting.value = true; writeError.value = '';
  try { await api.deleteExamReport(report.value.id); await router.push('/health/reports'); }
  catch (e) { writeError.value = errorMessage(e); } finally { deleting.value = false; }
}
const compareOn = ref(false), comparing = ref(false), compareError = ref(''), compareLoaded = ref(false);
async function compare() {
  compareOn.value = !compareOn.value;
  if (!compareOn.value || compareLoaded.value) return;
  const currentId = id.value; comparing.value = true; compareError.value = '';
  try {
    // Report list is ordered reportDate DESC, id DESC. Walk pages to find its actual predecessor.
    let found = false, previousId: string | null = null;
    for (let page = 1; ; page++) {
      const result = await api.getExamReports(page, 50);
      for (const card of result.records) { if (found) { previousId = card.id; break; } if (card.id === currentId) found = true; }
      if (previousId || !result.records.length || page * result.pageSize >= result.total) break;
    }
    const result = previousId ? await api.getExamReport(previousId) : null;
    if (currentId === id.value) { previous.value = result; compareLoaded.value = true; }
  } catch (e) { if (currentId === id.value) compareError.value = errorMessage(e); }
  finally { if (currentId === id.value) comparing.value = false; }
}
const compareRows = computed(() => {
  if (!report.value?.hospital || previous.value?.hospital !== report.value.hospital) return [];
  return items.value.flatMap(cur => {
    const matches = previous.value?.items.filter(p => p.shortName === cur.shortName && p.itemGroup === cur.itemGroup && p.unit === cur.unit) ?? [];
    const prev = matches.length === 1 ? matches[0] : null;
    if (!prev || cur.numericValue == null || prev.numericValue == null || !Number.isFinite(Number(cur.numericValue)) || !Number.isFinite(Number(prev.numericValue))) return [];
    return [{ cur, prev, delta: Number(cur.numericValue) - Number(prev.numericValue) }];
  });
});
function isWorse(cur: ExamItem, delta: number) { return cur.abnormalFlag === 'high' ? delta > 0 : cur.abnormalFlag === 'low' ? delta < 0 : cur.abnormalFlag === 'critical'; }
watch(id, () => { compareLoaded.value = false; comparing.value = false; compareError.value = ''; void load(); }, { immediate: true });
</script>

<template>
  <div class="report-page">
    <nav class="crumbs" aria-label="面包屑"><RouterLink to="/health/reports">体检报告</RouterLink><Icon name="caret-right" :size="12" /><span>{{ isNew ? '录入报告' : '报告详情' }}</span></nav>
    <div v-if="loading" class="card empty" role="status">正在加载报告…</div>
    <div v-else-if="loadError" class="card empty" role="alert"><strong>{{ loadError }}</strong><button class="btn ghost sm" @click="load">重试</button></div>
    <div v-else-if="notFound" class="card empty"><Icon name="file-text" :size="28" /><strong>未找到这份报告</strong><span>报告不存在，或不属于当前账号。</span><RouterLink class="btn ghost sm" to="/health/reports">回到报告列表</RouterLink></div>
    <form v-else-if="editing" class="card block report-form" @submit.prevent="save">
      <header class="block-head"><h2>{{ isNew ? '录入体检报告' : '编辑体检报告' }}</h2><span class="note">仅支持手工录入；指标项将整组保存。</span></header>
      <div class="form-grid"><label>报告编号<input v-model="form.reportNo" maxlength="64" /></label><label>体检机构<input v-model="form.hospital" maxlength="128" /></label><label>报告日期<input v-model="form.reportDate" type="date" required /></label></div>
      <label>摘要<textarea v-model="form.summary" rows="2" /></label><label>机构结论<textarea v-model="form.conclusion" rows="3" maxlength="500" /></label>
      <header class="block-head"><h2>体检指标（{{ form.items.length }}）</h2><button type="button" class="btn ghost sm" :disabled="saving" @click="addItem">添加指标</button></header>
      <p v-if="!form.items.length" class="note">尚未录入指标，可先保存报告基本信息。</p>
      <fieldset v-for="(item, index) in form.items" :key="index" :disabled="saving">
        <legend>指标 {{ index + 1 }}</legend>
        <div class="form-grid"><label>项目名称<input v-model="item.itemName" required maxlength="128" /></label><label>简称<input v-model="item.shortName" required maxlength="32" /></label><label>结果原文<input v-model="item.itemValue" required maxlength="64" /></label><label>单位<input v-model="item.unit" maxlength="32" /></label><label>参考范围原文<input v-model="item.refText" maxlength="64" /></label><label>异常标记<select v-model="item.abnormalFlag"><option v-for="(label, flag) in flags" :key="flag" :value="flag">{{ label }}</option></select></label><label>数值（非数值结果留空）<input v-model="item.numericValue" type="number" step="0.0001" /></label><label>参考下限<input v-model="item.refLow" type="number" step="0.0001" /></label><label>参考上限<input v-model="item.refHigh" type="number" step="0.0001" /></label><label>项目组<input v-model="item.itemGroup" maxlength="64" /></label></div>
        <label>西医解读<textarea v-model="item.westernInterpretation" rows="2" maxlength="512" /></label><label>中医解读<textarea v-model="item.tcmInterpretation" rows="2" maxlength="512" /></label>
        <button type="button" class="btn ghost sm" @click="form.items.splice(index, 1)">移除此指标</button>
      </fieldset>
      <p v-if="writeError" role="alert">{{ writeError }}</p><div class="form-actions"><button class="btn sm" :disabled="saving">{{ saving ? '保存中…' : '保存报告' }}</button><RouterLink v-if="isNew && !saving" class="btn ghost sm" to="/health/reports">取消</RouterLink><button v-else-if="!isNew" type="button" class="btn ghost sm" :disabled="saving" @click="editing = false">取消</button></div>
    </form>
    <div v-else-if="report" class="rp-cols">
      <div class="rp-main">
        <section class="card head"><header class="head-top"><div><p class="eyebrow"><Icon name="file-text" :size="13" />体检报告 · {{ report.reportNo || report.id }}</p><h2 class="report-title">{{ report.hospital || '机构未填写' }}</h2><p class="meta">{{ report.reportDate }}</p></div><div class="head-count"><p><span class="num">{{ report.itemCount }}</span><em>项目数</em></p><p class="bad"><span class="num">{{ report.abnormalCount }}</span><em>异常数</em></p></div></header>
          <p class="summary">{{ report.summary || '暂无报告摘要' }}</p><p v-if="report.conclusion" class="summary">机构结论：{{ report.conclusion }}</p>
          <div class="head-acts"><button class="btn ghost sm" :disabled="comparing" :aria-expanded="compareOn" @click="compare"><Icon name="shuffle" :size="14" />对比上次</button><button v-if="report.source === 'manual'" class="btn ghost sm" :disabled="deleting" @click="startEdit">编辑报告</button><button class="btn ghost sm" :disabled="deleting" @click="remove">{{ deleting ? '删除中…' : '删除报告' }}</button><button class="btn ghost sm" disabled title="当前版本未开通 PDF 导出">导出 PDF（未开通）</button></div><p v-if="writeError" role="alert">{{ writeError }}</p>
          <div v-if="compareOn" class="cmp"><h3>与上次报告对比</h3><p v-if="comparing" role="status">正在查找历史报告…</p><p v-else-if="compareError" role="alert">{{ compareError }}<button class="btn ghost sm" @click="compareOn = false; compare()">重试</button></p><p v-else-if="!previous" class="note">没有更早的报告。</p><template v-else><p class="note">上次报告 {{ previous.reportDate }} · {{ previous.hospital || '机构未填写' }}</p><ul><li v-for="row in compareRows" :key="row.cur.id"><span class="chip">{{ row.cur.shortName }}</span><span class="cnum num">{{ row.prev.itemValue }}</span><Icon name="arrow-right" :size="12" /><span class="cnum num">{{ row.cur.itemValue }}</span><em class="num" :class="{ trade: isWorse(row.cur, row.delta) }">{{ row.delta > 0 ? '+' : '' }}{{ Number(row.delta.toFixed(4)) }} {{ row.cur.unit }}</em></li></ul><p v-if="!compareRows.length" class="note">没有同机构、同项目组、同单位且具备数值结果的可比指标。</p></template><p class="note">仅对同机构的同类数值项目计算差值，不推导诊断结论。</p></div>
        </section>
        <section class="card block"><header class="block-head"><h2>项目明细</h2><p class="sub">本报告完整指标 {{ items.length }} 条</p></header><div class="seg" role="group" aria-label="项目筛选"><button :class="{ on: tab === 'all' }" @click="tab = 'all'">全部项目 <em>{{ items.length }}</em></button><button :class="{ on: tab === 'abn' }" @click="tab = 'abn'">仅异常 <em>{{ abnormal.length }}</em></button><button :class="{ on: tab === 'ok' }" @click="tab = 'ok'">正常 <em>{{ normal.length }}</em></button></div>
          <ul class="rows"><li v-for="it in shown" :key="it.id" class="row" :class="{ abn: it.abnormalFlag !== 'normal' }"><button class="row-btn" :aria-expanded="Boolean(open[it.id])" :aria-controls="'d-' + it.id" @click="open[it.id] = !open[it.id]"><span class="rname">{{ it.itemName }} <span class="chip">{{ it.shortName }}</span></span><span class="rval"><b class="num" :class="it.abnormalFlag !== 'normal' ? 'trade' : 'ink'">{{ it.itemValue }}</b><i>{{ it.unit }} · {{ flags[it.abnormalFlag] }}</i><Icon :name="open[it.id] ? 'caret-down' : 'caret-right'" :size="12" /></span></button><div v-if="open[it.id]" :id="'d-' + it.id" class="rdetail"><dl><div><dt>参考范围</dt><dd>{{ it.refText || '未提供' }}</dd></div><div><dt>西医解读</dt><dd>{{ it.westernInterpretation || '未提供解读' }}</dd></div><div><dt>中医视角</dt><dd>{{ it.tcmInterpretation || '未提供解读' }}</dd></div></dl><p class="note">解读来自报告记录，仅供参考，不构成诊断。</p></div></li></ul><p v-if="!shown.length" class="note">该筛选下暂无项目。</p>
        </section>
      </div>
      <aside class="rp-side"><section class="card block source"><header class="block-head"><h2>数据来源</h2></header><ul><li><Icon name="file-text" :size="14" /><span>{{ report.source === 'manual' ? '本人手工录入' : report.source }} · {{ report.parseStatus }}</span></li><li><Icon name="clock" :size="14" /><span>创建时间 {{ report.createdAt }}</span></li><li v-if="report.parsedAt"><Icon name="list-checks" :size="14" /><span>处理时间 {{ report.parsedAt }}</span></li></ul><p class="note">请与体检机构原始报告核对，不根据缺失数据推导结论。</p></section><section class="card block"><header class="block-head"><h2>健康管理</h2></header><p class="note">本页不自动生成复查日期或治疗建议。复查与诊疗请遵医嘱。</p><RouterLink class="btn ghost sm wide" to="/health/plan">查看调理方案</RouterLink><RouterLink class="btn ghost sm wide" to="/health/profile">查看健康档案</RouterLink></section></aside>
    </div>
  </div>
</template>

<style scoped lang="scss">
.report-form { display: grid; gap: 14px; label { display: grid; gap: 5px; font-size: 13px; } input, select, textarea { width: 100%; padding: 8px 10px; background: var(--surface-2); color: var(--ink); border: 1px solid var(--line); border-radius: var(--radius-sm); } fieldset { display: grid; gap: 12px; padding: 14px; border: 1px solid var(--line); border-radius: var(--radius-md); } legend { padding: 0 6px; font-size: 13px; color: var(--ink-3); } }
.form-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 12px; }
.form-actions { display: flex; gap: 8px; }
[role="alert"] { color: var(--trade); }
.head-acts { flex-wrap: wrap; }
.report-page { display: grid; gap: 16px; }
.crumbs { display: flex; align-items: center; gap: 8px; color: var(--ink-3); font-size: 12.5px; }
.crumbs a:hover { color: var(--brand); }
.crumbs :deep(svg) { width: 10px; }

.rp-cols { display: grid; grid-template-columns: minmax(0, 1fr) 320px; gap: 18px; align-items: start; }
.rp-main, .rp-side { display: grid; gap: 18px; min-width: 0; }
.block { padding: 18px 20px; }
.block-head { display: flex; align-items: baseline; justify-content: space-between; gap: 14px; flex-wrap: wrap; margin-bottom: 14px; }
.block-head h2 { font-size: 17px; font-weight: 700; }
.block-head .sub { color: var(--ink-3); font-size: 12px; }
.note { color: var(--ink-3); font-size: 11.5px; line-height: 1.6; }
.disclaim { margin-top: 14px; padding-top: 12px; border-top: 1px dashed var(--line-2); color: var(--ink-3); font-size: 11.5px; }
.btn.wide { width: 100%; margin-top: 12px; justify-content: center; }
.btn[disabled] { opacity: 0.6; cursor: not-allowed; }

.head { padding: 20px 22px; }
.head-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; flex-wrap: wrap; }
.eyebrow { display: flex; align-items: center; gap: 6px; color: var(--brand); font-size: 11.5px; font-weight: 600; }
.head h1, .head .report-title { margin-top: 6px; font-size: 22px; font-weight: 700; letter-spacing: -0.02em; }
.meta { margin-top: 4px; color: var(--ink-3); font-size: 12px; }
.head-count { display: flex; gap: 18px; }
.head-count p { display: grid; justify-items: center; }
.head-count span { font-size: 28px; font-weight: 700; line-height: 1.1; }
.head-count em { font-style: normal; color: var(--ink-3); font-size: 11.5px; }
.head-count .bad span { color: var(--trade); }
.summary { margin-top: 12px; max-width: 74ch; color: var(--ink-2); font-size: 13.5px; line-height: 1.75; }
.head-acts { display: flex; align-items: center; gap: 8px; margin-top: 14px; padding-top: 14px; border-top: 1px solid var(--line); }
.head-acts .note { margin-left: 4px; }

.cmp { margin-top: 14px; padding: 14px 16px; border: 1px solid var(--brand-line); border-radius: var(--radius-md); background: var(--brand-tint); }
.cmp h3 { font-size: 13.5px; font-weight: 700; }
.cmp ul { display: grid; gap: 8px; margin-top: 10px; }
.cmp li { display: flex; align-items: center; gap: 10px; font-size: 13px; }
.cmp li :deep(svg) { color: var(--ink-3); }
.cmp .cnum { min-width: 52px; font-weight: 600; }
.cmp .cnum.trade, .cmp em.trade { color: var(--trade); }
.cmp em { margin-left: auto; font-style: normal; color: var(--ink-3); }
.cmp .note { margin-top: 10px; }

.seg { display: flex; gap: 4px; margin-bottom: 14px; }
.seg button {
  display: inline-flex; align-items: center; gap: 6px; padding: 5px 14px; border: 1px solid var(--line);
  border-radius: var(--radius-pill); background: var(--surface-2); color: var(--ink-2); font-size: 12.5px; cursor: pointer;
  transition: background 0.2s, border-color 0.2s, color 0.2s;
}
.seg button em { font-style: normal; color: var(--ink-3); font-size: 11.5px; }
.seg button:hover { border-color: var(--brand-line); color: var(--brand); }
.seg button.on { background: var(--brand); border-color: var(--brand); color: var(--on-brand); font-weight: 600; }
.seg button.on em { color: var(--on-brand); opacity: 0.82; }

.rows { display: grid; gap: 10px; }
.row { border: 1px solid var(--line); border-radius: var(--radius-md); background: var(--surface-2); }
.row.abn { border-left: 3px solid var(--trade); }
.row-btn { display: flex; align-items: center; justify-content: space-between; gap: 14px; width: 100%; padding: 12px 14px; border: 0; background: none; text-align: left; cursor: pointer; }
.rname { display: flex; align-items: center; gap: 8px; font-size: 14px; font-weight: 600; }
.rval { display: flex; align-items: baseline; gap: 6px; }
.rval b { font-size: 18px; font-weight: 700; }
.rval b.trade { color: var(--trade); }
.rval b.ink { color: var(--ink); }
.rval i { font-style: normal; color: var(--ink-3); font-size: 11px; }
.rval :deep(svg) { color: var(--ink-3); align-self: center; }
.rdetail { padding: 0 14px 14px; border-top: 1px solid var(--line); }
.rdetail dl { display: grid; gap: 10px; padding-top: 12px; }
.rdetail dt { color: var(--ink-3); font-size: 11px; }
.rdetail dd { margin: 1px 0 0; color: var(--ink-2); font-size: 12.5px; line-height: 1.6; }
.rdetail .note { margin-top: 10px; }

.tl { display: grid; gap: 0; }
.tl li { position: relative; display: flex; gap: 12px; padding: 0 0 18px 0; }
.tl li:not(:last-child)::before { content: ''; position: absolute; top: 30px; bottom: 2px; left: 14px; width: 1px; background: var(--line-2); }
.tl-icon { position: relative; z-index: 1; display: grid; place-items: center; width: 28px; height: 28px; flex: none; border-radius: var(--radius-pill); background: var(--brand-tint); color: var(--brand); border: 1px solid var(--brand-line); }
.tl-title { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; font-size: 14px; font-weight: 600; }
.tl-title em { font-style: normal; color: var(--ink-3); font-size: 11.5px; }
.tl-why { margin-top: 3px; color: var(--ink-2); font-size: 12.5px; line-height: 1.6; }

.plan { display: grid; }
.plan li { display: flex; gap: 12px; padding: 12px 0; border-bottom: 1px solid var(--line); }
.plan li:last-child { border-bottom: 0; }
.picon { display: grid; place-items: center; width: 30px; height: 30px; flex: none; border-radius: var(--radius-sm); background: var(--brand-tint); color: var(--brand); }
.ptitle { font-size: 13.5px; font-weight: 600; }
.pline { margin-top: 2px; color: var(--ink-3); font-size: 12px; line-height: 1.6; }
.kits { display: grid; gap: 12px; }
.source ul { display: grid; gap: 10px; }
.source li { display: flex; align-items: flex-start; gap: 9px; color: var(--ink-2); font-size: 12px; line-height: 1.6; }
.source li :deep(svg) { flex: none; margin-top: 2px; color: var(--brand); }
.source .note { margin-top: 12px; padding-top: 12px; border-top: 1px solid var(--line); }

.drop-enter-active, .drop-leave-active { transition: opacity 0.2s; }
.drop-enter-from, .drop-leave-to { opacity: 0; }

@media (max-width: 1080px) {
  .rp-cols { grid-template-columns: 1fr; }
}

@media (max-width: 640px) {
  .head h1,
  .head .report-title { font-size: 19px; }
  .head-count { width: 100%; justify-content: flex-start; }
  .tl-title { flex-direction: column; gap: 2px; }
}
</style>
