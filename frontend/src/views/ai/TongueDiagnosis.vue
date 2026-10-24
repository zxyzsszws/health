<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue';
import { RouterLink } from 'vue-router';
import Icon from '@/components/Icon.vue';
import BaseChart from '@/components/Charts/BaseChart.vue';
import { captureSteps, createTongueRecord, executeAnalysis, getAnalysis, getLatestAnalysis, getQuestionnaire, getTongueRecord, listTongueRecords } from '@/api/ai';
import { ApiError, errorMessage } from '@/api/http';
import type { Questionnaire, TongueAnalysis, TongueRecord } from '@/types/ai';
import { useUserStore } from '@/stores/user';

const user = useUserStore();
const loading = ref(true);
const loadError = ref('');
const errorMsg = ref('');
const busy = ref(false);
const progress = ref(0);
const questionnaire = ref<Questionnaire | null>(null);
const answers = ref<Record<string, number>>({});
const latest = ref<TongueAnalysis | null>(null);
const history = ref<TongueRecord[]>([]);
const page = ref(1);
const total = ref(0);
const historyBusy = ref(false);
const recordId = ref<string | null>(null);
const previewUrl = ref('');
const captureSource = ref<'camera' | 'upload'>('camera');
const videoEl = ref<HTMLVideoElement | null>(null);
const fileEl = ref<HTMLInputElement | null>(null);
const cameraOn = ref(false);
let stream: MediaStream | null = null;
let disposed = false;
let wakePoll: (() => void) | undefined;
let pollTimer: number | undefined;
const complete = computed(() => questionnaire.value?.items.every((q) => answers.value[q.code] !== undefined) ?? false);
const radarOption = computed(() => {
  void user.theme;
  const brand = getComputedStyle(document.documentElement).getPropertyValue('--chart-1').trim();
  const scores = latest.value?.constitutionScores ?? [];
  return {
    tooltip: {},
    radar: { indicator: scores.map((s) => ({ name: s.name, max: 100 })), radius: '65%' },
    series: [{ type: 'radar', data: [{ value: scores.map((s) => s.score), name: '体质得分', areaStyle: { opacity: 0.16 }, itemStyle: { color: brand } }] }],
  };
});

async function loadHistory(target = page.value) {
  historyBusy.value = true;
  try {
    const result = await listTongueRecords(target, 10);
    if (disposed) return;
    history.value = result.records;
    total.value = result.total;
    page.value = target;
  } finally {
    historyBusy.value = false;
  }
}
async function changePage(target: number) {
  try { await loadHistory(target); } catch (e) { errorMsg.value = errorMessage(e); }
}
async function load() {
  loading.value = true;
  loadError.value = '';
  try {
    const [scale, result] = await Promise.all([getQuestionnaire(), getLatestAnalysis(), loadHistory(1)]);
    if (disposed) return;
    questionnaire.value = scale;
    latest.value = result;
  } catch (e) { loadError.value = errorMessage(e); }
  finally { loading.value = false; }
}
function stopCamera() {
  stream?.getTracks().forEach((t) => t.stop());
  stream = null;
  cameraOn.value = false;
}
function setPreview(url: string) {
  if (previewUrl.value.startsWith('blob:')) URL.revokeObjectURL(previewUrl.value);
  previewUrl.value = url;
}
async function openCamera() {
  errorMsg.value = '';
  stopCamera();
  try {
    const acquired = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: { ideal: 720 } } });
    if (disposed) { acquired.getTracks().forEach((t) => t.stop()); return; }
    stream = acquired;
    cameraOn.value = true;
    await nextTick();
    if (videoEl.value) { videoEl.value.srcObject = stream; await videoEl.value.play(); }
  } catch { stopCamera(); errorMsg.value = '摄像头不可用，可选择本地照片，或直接填写问卷。'; }
}
function shoot() {
  const video = videoEl.value;
  if (!video || !video.videoWidth) return;
  const canvas = document.createElement('canvas');
  canvas.width = video.videoWidth;
  canvas.height = video.videoHeight;
  canvas.getContext('2d')?.drawImage(video, 0, 0);
  setPreview(canvas.toDataURL('image/jpeg', 0.72));
  captureSource.value = 'camera';
  stopCamera();
}
function onFile(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  if (!file.type.startsWith('image/') || file.size > 10 * 1024 * 1024) {
    errorMsg.value = '请选择不超过 10MB 的图片';
    input.value = '';
    return;
  }
  stopCamera();
  setPreview(URL.createObjectURL(file));
  captureSource.value = 'upload';
  input.value = '';
}
function wait(ms: number) {
  return new Promise<void>((resolve) => {
    wakePoll = resolve;
    pollTimer = window.setTimeout(() => { wakePoll = undefined; resolve(); }, ms);
  });
}
async function poll(id: string, delay = 800) {
  for (let attempt = 0; attempt < 75 && !disposed; attempt++) {
    await wait(delay);
    if (disposed) return;
    const record = await getTongueRecord(id);
    progress.value = record.progress;
    if (record.status === 'failed') throw new Error(record.failReason || '判定失败，可重试');
    if (record.status === 'analyzed') {
      if (!record.analysisId) throw new Error('判定已完成但缺少报告，请刷新后重试');
      latest.value = await getAnalysis(record.analysisId);
      recordId.value = null;
      await loadHistory(1);
      return;
    }
  }
  if (!disposed) throw new Error('判定仍在处理中，请稍后刷新查看历史记录');
}
async function analyze() {
  if (busy.value || !complete.value || !questionnaire.value) return;
  busy.value = true;
  errorMsg.value = '';
  stopCamera();
  try {
    if (!recordId.value) recordId.value = (await createTongueRecord(captureSource.value)).id;
    // 保留 recordId：网络失败后重试不会再建一条记录。
    const record = await getTongueRecord(recordId.value);
    if (record.status === 'analyzed' || record.status === 'analyzing') {
      await poll(record.id, 100);
    } else {
      const result = await executeAnalysis(record.id, questionnaire.value.version,
        questionnaire.value.items.map((item) => ({ code: item.code, score: answers.value[item.code]! })));
      progress.value = result.progress;
      await poll(record.id, result.pollAfterMs);
    }
  } catch (e) {
    if (e instanceof ApiError && e.code === 5004) {
      try { questionnaire.value = await getQuestionnaire(); answers.value = {}; }
      catch { /* 原始版本错误仍显示在下方。 */ }
    }
    errorMsg.value = errorMessage(e);
  } finally { busy.value = false; }
}
onMounted(load);
onBeforeUnmount(() => {
  disposed = true;
  stopCamera();
  window.clearTimeout(pollTimer);
  wakePoll?.();
  if (previewUrl.value.startsWith('blob:')) URL.revokeObjectURL(previewUrl.value);
});
</script>

<template>
  <div class="container ai">
    <header class="ai-head">
      <div><h1>AI 舌诊 · 体质自评</h1><p>当前版本按问卷判定体质倾向，不进行图像识别。结果仅供健康参考，不替代医疗诊断。</p></div>
      <RouterLink to="/health" class="btn ghost sm">查看健康档案</RouterLink>
    </header>
    <p v-if="loading" class="card">正在加载问卷与记录…</p>
    <div v-else-if="loadError" class="card" role="alert">{{ loadError }} <button class="btn ghost sm" @click="load">重试</button></div>
    <div v-else class="ai-cols">
      <section class="card capture">
        <h2>舌象采集（可选）</h2>
        <div class="viewfinder">
          <video v-show="cameraOn" ref="videoEl" playsinline muted></video>
          <img v-if="previewUrl && !cameraOn" :src="previewUrl" alt="本地舌象预览" />
          <div v-if="!previewUrl && !cameraOn" class="vf-empty"><Icon name="camera" :size="28" /><span>可拍摄或选择照片作本地预览</span></div>
        </div>
        <div class="capture-actions">
          <button v-if="cameraOn" class="btn primary sm" :disabled="busy" @click="shoot">拍照</button>
          <button v-else class="btn primary sm" :disabled="busy" @click="openCamera">开启摄像头</button>
          <button class="btn ghost sm" :disabled="busy" @click="fileEl?.click()">选择照片</button>
          <input ref="fileEl" type="file" accept="image/*" hidden @change="onFile" />
        </div>
        <p class="note">照片只保留在当前浏览器页面，不会上传、保存或用于图像分析。</p>
        <ul class="tips"><li v-for="tip in captureSteps" :key="tip">{{ tip }}</li></ul>
        <form v-if="questionnaire" class="questionnaire" @submit.prevent="analyze">
          <h2>{{ questionnaire.title }}</h2>
          <p class="note">演示级简版量表，非正式临床诊断量表。请按实际情况回答全部题目。</p>
          <fieldset v-for="item in questionnaire.items" :key="item.code" :disabled="busy">
            <legend>{{ item.text }}</legend>
            <label v-for="(label, index) in questionnaire.scale.labels" :key="index">
              <input v-model="answers[item.code]" type="radio" :name="item.code" :value="questionnaire.scale.min + index" required />{{ label }}
            </label>
          </fieldset>
          <p v-if="errorMsg" role="alert" class="error">{{ errorMsg }}</p>
          <button class="btn primary" :disabled="!complete || busy">{{ busy ? `正在判定 ${progress}%` : '提交问卷并判定' }}</button>
          <p class="note">提交前需先建立健康档案。<RouterLink to="/health">前往档案</RouterLink></p>
        </form>
      </section>
      <div class="results">
        <section v-if="latest" class="card verdict">
          <h2>{{ latest.syndrome }}</h2>
          <p class="note">{{ latest.analyzedAt }} · 问卷自评<span v-if="latest.confidence !== null"> · 置信度 {{ latest.confidence }}</span></p>
          <p>{{ latest.summary }}</p>
          <RouterLink class="btn ghost sm" :to="`/ai/report/${latest.id}`">查看完整体质报告</RouterLink>
        </section>
        <section v-else class="card"><h2>尚无体质报告</h2><p class="note">完成左侧问卷后，即可查看九维得分和调理建议。</p></section>
        <section v-if="latest" class="card"><h2>九种体质得分</h2><BaseChart :option="radarOption" height="300px" /></section>
        <section class="card">
          <h2>历史记录</h2>
          <p v-if="!history.length" class="note">暂无记录</p>
          <ul class="history">
            <li v-for="record in history" :key="record.id">
              <RouterLink v-if="record.analysisId" :to="`/ai/report/${record.analysisId}`">{{ record.captureTime }}</RouterLink>
              <span v-else>{{ record.captureTime }}</span>
              <span>{{ record.status === 'analyzed' ? '已完成' : record.status === 'failed' ? (record.failReason || '失败') : record.status === 'analyzing' ? `处理中 ${record.progress}%` : '待提交问卷' }}</span>
            </li>
          </ul>
          <div class="capture-actions"><button class="btn ghost sm" :disabled="page <= 1 || historyBusy" @click="changePage(page - 1)">上一页</button><span>{{ page }} / {{ Math.max(1, Math.ceil(total / 10)) }}</span><button class="btn ghost sm" :disabled="page * 10 >= total || historyBusy" @click="changePage(page + 1)">下一页</button></div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.ai, .results, .questionnaire { display: grid; gap: 18px; }
.ai-head { display: flex; justify-content: space-between; gap: 18px; align-items: end; flex-wrap: wrap; h1 { font-size: 26px; } p { color: var(--ink-3); font-size: 13px; margin-top: 6px; } }
.ai-cols { display: grid; grid-template-columns: minmax(340px, 1fr) minmax(0, 1.25fr); gap: 18px; align-items: start; }
.card { padding: 20px; h2 { font-size: 18px; margin-bottom: 12px; } }
.viewfinder { aspect-ratio: 4 / 3; border-radius: var(--radius-md); overflow: hidden; background: var(--surface-3); position: relative; img, video { width: 100%; height: 100%; object-fit: cover; } }
.vf-empty { position: absolute; inset: 0; display: grid; place-content: center; justify-items: center; gap: 12px; color: var(--ink-3); font-size: 13px; }
.capture-actions { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; margin-top: 14px; }
.note, .tips { color: var(--ink-3); font-size: 12px; line-height: 1.8; margin-top: 10px; }
.tips { padding-left: 18px; }
.questionnaire { margin-top: 24px; fieldset { border: 0; padding: 0; } legend { font-size: 14px; margin-bottom: 8px; } label { display: inline-flex; gap: 4px; margin: 4px 12px 4px 0; font-size: 13px; align-items: center; } }
.verdict { p { line-height: 1.8; margin-bottom: 12px; } }
.history { display: grid; gap: 10px; li { display: flex; justify-content: space-between; gap: 12px; border-bottom: 1px solid var(--line); padding: 12px 0; font-size: 13px; } }
.error { color: var(--trade); }
@media (max-width: 900px) { .ai-cols { grid-template-columns: 1fr; } }
</style>
