<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { RouterLink, useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import BaseChart from '@/components/Charts/BaseChart.vue';
import { getAnalysis, getTongueRecord } from '@/api/ai';
import { getCarePlans } from '@/api/health';
import { errorMessage } from '@/api/http';
import type { TongueAnalysis, TongueRecord } from '@/types/ai';
import type { CarePlan } from '@/types/health';
import { useUserStore } from '@/stores/user';

const route = useRoute();
const user = useUserStore();
const detail = ref<TongueAnalysis | null>(null);
const record = ref<TongueRecord | null>(null);
const plan = ref<CarePlan | null>(null);
const loading = ref(true);
const error = ref('');
const planError = ref('');
const planLoading = ref(false);
let generation = 0;
const features = computed(() => {
  const d = detail.value;
  return d ? [
    { label: '舌色', value: d.tongueColor }, { label: '舌形', value: d.tongueShape },
    { label: '苔色', value: d.coatingColor }, { label: '苔质', value: d.coatingThickness },
    { label: '齿痕', value: d.toothMark }, { label: '舌下络脉', value: d.sublingualVein },
  ] : [];
});
// 九维始终按服务端 §1.7 顺序绘制，不按分数重排；名次单独展示 rank。
const scores = computed(() => detail.value?.constitutionScores ?? []);
const radarOption = computed(() => {
  void user.theme;
  const brand = getComputedStyle(document.documentElement).getPropertyValue('--chart-1').trim();
  return {
    tooltip: {},
    radar: { indicator: scores.value.map((s) => ({ name: s.name, max: 100 })), radius: '65%' },
    series: [{ type: 'radar', data: [{ value: scores.value.map((s) => s.score), name: '体质得分', areaStyle: { opacity: 0.16 }, itemStyle: { color: brand } }] }],
  };
});
async function loadPlan(analysisId: string, current: number) {
  planLoading.value = true;
  try {
    // 历史报告只显示自己的方案，不把当前 active 方案套到旧报告上。
    for (let page = 1; current === generation; page++) {
      const result = await getCarePlans(page, 50);
      if (current !== generation) return;
      const found = result.records.find((item: CarePlan) => item.sourceAnalysisId === analysisId);
      if (found) { plan.value = found; return; }
      if (page * result.pageSize >= result.total || !result.records.length) return;
    }
  } catch (e) { if (current === generation) planError.value = errorMessage(e); }
  finally { if (current === generation) planLoading.value = false; }
}
async function load() {
  const current = ++generation;
  loading.value = true;
  error.value = '';
  planError.value = '';
  detail.value = null;
  record.value = null;
  plan.value = null;
  try {
    const analysis = await getAnalysis(String(route.params.id));
    const source = await getTongueRecord(analysis.tongueRecordId);
    if (current !== generation) return;
    detail.value = analysis;
    record.value = source;
    void loadPlan(analysis.id, current);
  } catch (e) { if (current === generation) error.value = errorMessage(e); }
  finally { if (current === generation) loading.value = false; }
}
watch(() => route.params.id, load, { immediate: true });
onBeforeUnmount(() => { generation++; });
</script>

<template>
  <div class="tongue-page">
    <nav class="crumbs"><RouterLink to="/health/assessment">体质自评</RouterLink><Icon name="caret-right" :size="12" /><span>报告详情</span></nav>
    <p v-if="loading" class="card">正在读取报告…</p>
    <div v-else-if="error" class="card empty" role="alert"><strong>报告读取失败</strong><p>{{ error }}</p><button class="btn ghost sm" @click="load">重试</button></div>
    <template v-else-if="detail">
      <section class="card head">
        <p class="eyebrow">问卷体质判定结果</p>
        <h2 class="report-title">{{ detail.syndrome }}</h2>
        <p class="note">采集于 {{ record?.captureTime }} · 判定于 {{ detail.analyzedAt }}</p>
        <p v-if="record?.environment" class="note">{{ record.environment.device || '未记录设备' }} · {{ record.environment.light || '未记录光线' }}</p>
        <p class="summary">{{ detail.summary }}</p>
        <RouterLink class="btn ghost sm" to="/health/assessment">重新自评</RouterLink>
      </section>
      <div class="tp-cols">
        <div class="tp-main">
          <section class="card block">
            <h2>九种体质得分</h2>
            <BaseChart :option="radarOption" height="300px" />
            <ul class="bars"><li v-for="score in scores" :key="score.name"><span>{{ score.name }}</span><span class="btrack"><i :style="{ width: `${score.score}%` }"></i></span><b>{{ score.score }}</b><small>第 {{ score.rank }} 名</small></li></ul>
          </section>
          <section class="card block">
            <h2>判定依据</h2>
            <ul v-if="detail.causes.length" class="causes"><li v-for="cause in detail.causes" :key="cause.cause"><strong>{{ cause.cause }}</strong><p class="note">{{ cause.evidence }}</p></li></ul>
            <p v-else class="note">本次未判定偏颇体质。</p>
            <p class="summary">{{ detail.suggestion }}</p>
            <p class="disclaim">当前为问卷自评结果，不是医疗诊断；身体不适或指标异常请及时就医。</p>
          </section>
          <section class="card block">
            <h2>舌象特征</h2>
            <p class="note">当前版本未启用图像识别，以下空项不代表正常或异常。</p>
            <dl class="feats"><div v-for="feature in features" :key="feature.label"><dt>{{ feature.label }}</dt><dd>{{ feature.value ?? '未识别' }}</dd></div></dl>
          </section>
        </div>
        <aside class="tp-side">
          <section class="card block">
            <h2>本次调理方案</h2>
            <p v-if="planLoading" class="note">正在读取关联方案…</p>
            <p v-else-if="planError" role="alert" class="note">{{ planError }}</p>
            <template v-else-if="plan">
              <h3>{{ plan.title }}</h3>
              <p class="note">{{ plan.syndrome }} · {{ plan.status === 'active' ? '生效中' : plan.status === 'archived' ? '已归档' : '草稿' }}</p>
              <p class="note">创建于 {{ plan.createdAt }}<span v-if="plan.validFrom"> · 生效于 {{ plan.validFrom }}</span></p>
              <ul class="plan"><li v-for="group in plan.adviceGroups" :key="group.groupCode"><strong>{{ group.groupTitle }}</strong><p v-for="line in group.content" :key="line">{{ line }}</p><small v-if="group.evidence">{{ group.evidence }}</small></li></ul>
            </template>
            <p v-else class="note">暂无关联方案。方案生成失败不影响本次判定结果。</p>
            <RouterLink class="btn ghost sm" to="/health/plan">查看健康档案与当前方案</RouterLink>
          </section>
          <section class="card block"><h2>判定来源</h2><p class="note">{{ detail.engineCode }} · {{ detail.engineVersion }}</p><p class="note">体质得分来自问卷自评，不从照片推测。照片不上传、不保存。</p></section>
        </aside>
      </div>
    </template>
  </div>
</template>

<style scoped lang="scss">
.tongue-page, .tp-main, .tp-side { display: grid; gap: 18px; }
.crumbs { display: flex; align-items: center; gap: 8px; color: var(--ink-3); font-size: 13px; }
.card { padding: 22px; h2 { font-size: 18px; margin-bottom: 14px; } h3 { font-size: 15px; } }
.head h1,
.head .report-title { font-size: 24px; margin: 6px 0; font-weight: 700; letter-spacing: -0.02em; }
.eyebrow { color: var(--brand); font-size: 13px; }
.note { color: var(--ink-3); font-size: 12px; line-height: 1.8; }
.summary { line-height: 1.8; font-size: 14px; margin: 16px 0; }
.tp-cols { display: grid; grid-template-columns: minmax(0, 1fr) minmax(280px, 0.65fr); gap: 18px; align-items: start; }
.tp-main, .tp-side { min-width: 0; }
.bars { display: grid; gap: 10px; li { display: flex; gap: 10px; align-items: center; font-size: 13px; } li > span:first-child { width: 54px; } b { width: 28px; text-align: right; } small { width: 52px; color: var(--ink-3); } }
.btrack { flex: 1; height: 8px; border-radius: 6px; background: var(--surface-3); overflow: hidden; i { display: block; height: 100%; background: var(--brand); } }
.feats { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; margin-top: 14px; div { padding: 12px; border-radius: var(--radius-md); background: var(--surface-2); } dt { color: var(--ink-3); font-size: 12px; } dd { margin: 4px 0 0; font-size: 14px; } }
.causes, .plan { display: grid; gap: 14px; li { padding: 12px 0; border-bottom: 1px solid var(--line); } }
.plan { margin: 16px 0; strong { font-size: 14px; } p, small { color: var(--ink-2); font-size: 13px; line-height: 1.8; margin-top: 6px; } }
.disclaim { border-top: 1px dashed var(--line); padding-top: 12px; color: var(--ink-3); font-size: 12px; }
.empty { display: grid; justify-items: start; gap: 14px; }
@media (max-width: 900px) { .tp-cols { grid-template-columns: 1fr; } }
@media (max-width: 600px) { .feats { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
