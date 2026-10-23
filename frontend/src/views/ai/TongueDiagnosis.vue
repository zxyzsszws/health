<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue';
import { RouterLink } from 'vue-router';
import Icon from '@/components/Icon.vue';
import BaseChart from '@/components/Charts/BaseChart.vue';
import ProductCard from '@/components/ProductCard.vue';
import { captureSteps, history, latestAnalysis } from '@/api/ai';
import { useCards } from '@/composables/useCards';
import { useCartStore } from '@/stores/cart';
import { useUserStore } from '@/stores/user';

type Stage = 'idle' | 'live' | 'captured' | 'analyzing' | 'done' | 'error';

const cart = useCartStore();
const user = useUserStore();

const stage = ref<Stage>('idle');
const errorMsg = ref('');
const previewUrl = ref('');
const stepIndex = ref(-1);
const videoEl = ref<HTMLVideoElement | null>(null);
const fileEl = ref<HTMLInputElement | null>(null);
let stream: MediaStream | null = null;
let timers: number[] = [];

const features = computed(() => [
  { label: '舌色', value: latestAnalysis.tongueColor },
  { label: '舌形', value: latestAnalysis.tongueShape },
  { label: '苔色', value: latestAnalysis.coatingColor },
  { label: '苔质', value: latestAnalysis.coatingThickness },
  { label: '齿痕', value: latestAnalysis.toothMark },
  { label: '舌下络脉', value: latestAnalysis.sublingualVein },
]);

const recommended = ref(['sku-chenpu', 'sku-reishi', 'sku-footbath']);
// 选品规则仍是前端本地的，但卡片必须用后端下发的真实 ProductCardVO（才有 skuId 可加购）
const { cards: recommendedCards } = useCards(recommended);

async function addAllRecommended() {
  for (const c of recommendedCards.value) {
    const ok = await cart.add(c.skuId);
    if (ok) cart.notify(`${c.name} 已加入购物车`);
  }
}

const radarOption = computed(() => {
  void user.theme;
  const ink2 = getComputedStyle(document.documentElement).getPropertyValue('--ink-2').trim();
  const line = getComputedStyle(document.documentElement).getPropertyValue('--line').trim();
  const brand = getComputedStyle(document.documentElement).getPropertyValue('--chart-1').trim();
  return {
    tooltip: {},
    radar: {
      center: ['50%', '54%'],
      radius: '68%',
      indicator: latestAnalysis.scores.map((s) => ({ name: s.name, max: 100 })),
      axisName: { color: ink2, fontSize: 11 },
      splitLine: { lineStyle: { color: line } },
      splitArea: { areaStyle: { color: ['transparent'] } },
      axisLine: { lineStyle: { color: line } },
    },
    series: [
      {
        type: 'radar',
        symbolSize: 4,
        data: [
          {
            name: '体质得分',
            value: latestAnalysis.scores.map((s) => s.score),
            lineStyle: { color: brand, width: 2 },
            itemStyle: { color: brand },
            areaStyle: { color: brand, opacity: 0.16 },
          },
        ],
      },
    ],
  };
});

function stopCamera() {
  stream?.getTracks().forEach((t) => t.stop());
  stream = null;
}

function clearTimers() {
  timers.forEach((t) => window.clearTimeout(t));
  timers = [];
}

async function openCamera() {
  errorMsg.value = '';
  try {
    stream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: 'user', width: { ideal: 720 } },
    });
    stage.value = 'live';
    if (videoEl.value) {
      videoEl.value.srcObject = stream;
      await videoEl.value.play();
    }
  } catch (e) {
    stage.value = 'error';
    errorMsg.value = '摄像头不可用或被拒绝，可改用上传舌象照片。';
  }
}

function shoot() {
  if (!videoEl.value) return;
  const canvas = document.createElement('canvas');
  const v = videoEl.value;
  canvas.width = v.videoWidth || 640;
  canvas.height = v.videoHeight || 480;
  canvas.getContext('2d')?.drawImage(v, 0, 0);
  previewUrl.value = canvas.toDataURL('image/jpeg', 0.72);
  stopCamera();
  stage.value = 'captured';
}

function onFile(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0];
  if (!file) return;
  previewUrl.value = URL.createObjectURL(file);
  stage.value = 'captured';
}

function analyze() {
  stage.value = 'analyzing';
  stepIndex.value = 0;
  clearTimers();
  latestAnalysis.scores.slice(0, 3).forEach((_, i) => {
    timers.push(window.setTimeout(() => (stepIndex.value = i + 1), 620 * (i + 1)));
  });
  timers.push(window.setTimeout(() => (stage.value = 'done'), 2400));
}

function reset() {
  clearTimers();
  stopCamera();
  stepIndex.value = -1;
  stage.value = 'idle';
  errorMsg.value = '';
}

onBeforeUnmount(() => {
  clearTimers();
  stopCamera();
  if (previewUrl.value.startsWith('blob:')) URL.revokeObjectURL(previewUrl.value);
});
</script>

<template>
  <div class="container ai">
    <header class="ai-head">
      <div>
        <h1>AI 舌诊</h1>
        <p>拍一张舌象，得到体质倾向与对应商品搭配。结果需由执业中医师复核。</p>
      </div>
      <RouterLink to="/health" class="btn ghost sm">查看健康档案</RouterLink>
    </header>

    <div class="ai-cols">
      <!-- 采集侧 -->
      <section class="card capture">
        <h2>舌象采集</h2>

        <div class="viewfinder" :class="[stage]">
          <video v-show="stage === 'live'" ref="videoEl" playsinline muted></video>
          <img v-if="previewUrl && stage !== 'live'" :src="previewUrl" alt="已采集的舌象照片" />
          <div v-if="stage === 'idle' || stage === 'error'" class="vf-empty">
            <Icon name="camera" :size="28" />
            <strong>{{ stage === 'error' ? '摄像头未就绪' : '尚未采集' }}</strong>
            <span>{{ stage === 'error' ? errorMsg : '请在自然光下，按下方四点提示拍摄' }}</span>
          </div>
          <div v-if="stage === 'analyzing'" class="vf-scan">
            <span class="scan-line"></span>
            <p>分析中 {{ stepIndex + 1 }} / 4</p>
          </div>
          <div class="vf-frame" aria-hidden="true"></div>
        </div>

        <div v-if="stage === 'analyzing'" class="steps">
          <p v-for="(s, i) in captureSteps" :key="s" :class="{ on: i <= stepIndex }">
            <Icon :name="i < stepIndex ? 'check-circle' : 'seal-check'" :size="14" />
            <span>{{ s }}</span>
          </p>
        </div>

        <div v-else class="capture-actions">
          <button v-if="stage === 'live'" class="btn primary" type="button" @click="shoot">
            <Icon name="camera" :size="15" />拍照
          </button>
          <button v-else class="btn primary" type="button" @click="openCamera">
            <Icon name="camera" :size="15" />开启摄像头
          </button>
          <button class="btn ghost" type="button" @click="fileEl?.click()">
            <Icon name="upload-simple" :size="15" />上传照片
          </button>
          <input ref="fileEl" type="file" accept="image/*" hidden @change="onFile" />
          <button v-if="stage === 'captured'" class="btn trade" type="button" @click="analyze">
            开始分析
          </button>
          <button v-if="stage === 'done' || stage === 'captured'" class="icon-btn" type="button" aria-label="重拍" @click="reset">
            <Icon name="arrows-clockwise" :size="15" />
          </button>
        </div>

        <ul class="tips">
          <li v-for="t in captureSteps" :key="t">{{ t }}</li>
        </ul>
      </section>

      <!-- 结果侧 -->
      <div class="results">
        <section class="card verdict" :class="{ dim: stage !== 'done' }">
          <header class="verdict-head">
            <div>
              <h2>{{ latestAnalysis.syndrome }}</h2>
              <p>
                {{ stage === 'done' ? '本次分析完成' : '以下为 ' + latestAnalysis.capturedAt + ' 的历史结果' }}
                · 置信度 {{ latestAnalysis.confidence }} 分
              </p>
            </div>
            <span class="verdict-mark"><Icon name="sparkle" :size="20" /></span>
          </header>

          <dl class="features">
            <div v-for="f in features" :key="f.label">
              <dt>{{ f.label }}</dt>
              <dd>{{ f.value }}</dd>
            </div>
          </dl>

          <p class="verdict-sum">{{ latestAnalysis.summary }}</p>
          <p class="verdict-env">
            <Icon name="eye" :size="13" />
            <span>{{ latestAnalysis.device }} · {{ latestAnalysis.light }}</span>
          </p>
          <RouterLink class="verdict-link" to="/ai/report/t-1">
            <span>查看完整体质报告</span>
            <Icon name="arrow-right" :size="14" />
          </RouterLink>
        </section>

        <div class="pair">
          <section class="card radar-card">
            <header class="card-head"><h2>九种体质得分</h2></header>
            <BaseChart :option="radarOption" height="268px" />
          </section>

          <section class="card">
            <header class="card-head">
              <h2>历史舌象</h2>
            </header>
            <ul class="history">
              <li v-for="h in history" :key="h.id" :class="h.status">
                <RouterLink v-if="h.status !== 'failed'" class="h-main" :to="`/ai/report/${h.id}`">
                  <p class="h-date">{{ h.date }}</p>
                  <p class="h-syndrome">{{ h.syndrome }}</p>
                </RouterLink>
                <div v-else class="h-main">
                  <p class="h-date">{{ h.date }}</p>
                  <p class="h-syndrome">{{ h.syndrome }}</p>
                </div>
                <span class="h-state">
                  <Icon v-if="h.status === 'failed'" name="warning-circle" :size="13" />
                  <Icon v-else name="check-circle" :size="13" />
                  <em>{{ h.status === 'failed' ? '光线不足' : h.confidence + ' 分' }}</em>
                </span>
              </li>
            </ul>
            <p class="history-note">失败记录可重拍，不生成方案。</p>
          </section>
        </div>

        <section class="card recs">
          <header class="card-head">
            <h2>按此体质搭配</h2>
            <button class="btn primary sm" type="button" @click="addAllRecommended">
              <Icon name="cart-simple" :size="14" />全部加入购物车
            </button>
          </header>
          <div class="rec-grid">
            <ProductCard v-for="c in recommendedCards" :key="c.id" :product="c" />
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.ai {
  display: grid;
  gap: 18px;
}

.ai-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  flex-wrap: wrap;

  h1 {
    font-size: 26px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }

  p {
    margin-top: 4px;
    max-width: 60ch;
    color: var(--ink-3);
    font-size: 13px;
  }
}

.ai-cols {
  display: grid;
  grid-template-columns: 360px minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

.card {
  padding: 18px;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;

  h2 {
    font-size: 16px;
    font-weight: 700;
  }
}

.capture h2 {
  margin-bottom: 14px;
  font-size: 16px;
  font-weight: 700;
}

.viewfinder {
  position: relative;
  aspect-ratio: 4 / 3;
  border-radius: var(--radius-md);
  overflow: hidden;
  background: var(--surface-3);
  border: 1px solid var(--line);

  video,
  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.vf-frame {
  position: absolute;
  inset: 14% 26%;
  border: 2px dashed color-mix(in srgb, var(--brand) 55%, transparent);
  border-radius: 50% 50% 46% 46%;
  pointer-events: none;
}

.vf-empty {
  position: absolute;
  inset: 0;
  display: grid;
  place-content: center;
  justify-items: center;
  gap: 6px;
  padding: 18px;
  text-align: center;
  color: var(--ink-3);

  :deep(svg) {
    color: var(--brand);
  }

  strong {
    color: var(--ink);
    font-size: 14px;
  }

  span {
    font-size: 12px;
    max-width: 30ch;
  }
}

.viewfinder.error .vf-frame {
  border-color: color-mix(in srgb, var(--trade) 60%, transparent);
}

.vf-scan {
  position: absolute;
  inset: 0;
  display: grid;
  place-content: center;
  justify-items: center;
  gap: 10px;
  background: color-mix(in srgb, var(--surface) 55%, transparent);
  color: var(--brand);
  font-size: 13px;
  font-weight: 600;

  .scan-line {
    position: absolute;
    left: 0;
    right: 0;
    height: 2px;
    background: var(--brand);
    animation: scan 1.4s var(--ease) infinite;
  }
}

@keyframes scan {
  0% {
    top: 12%;
  }
  50% {
    top: 86%;
  }
  100% {
    top: 12%;
  }
}

.capture-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 14px;
}

.steps {
  display: grid;
  gap: 7px;
  margin-top: 14px;

  p {
    display: flex;
    align-items: center;
    gap: 8px;
    color: var(--ink-3);
    font-size: 12.5px;
    opacity: 0.55;
    transition: opacity 0.2s, color 0.2s;

    &.on {
      opacity: 1;
      color: var(--ink);

      :deep(svg) {
        color: var(--brand);
      }
    }
  }
}

.tips {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  display: grid;
  gap: 5px;
  color: var(--ink-3);
  font-size: 11.5px;
  line-height: 1.6;

  li {
    list-style: decimal-leading-zero;
    margin-left: 16px;
  }
}

.results {
  display: grid;
  gap: 18px;
  min-width: 0;
}

.verdict {
  display: grid;
  gap: 14px;
  transition: opacity 0.3s;

  &.dim {
    opacity: 0.78;
  }
}

.verdict-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;

  h2 {
    font-size: 21px;
    font-weight: 700;
  }

  p {
    color: var(--ink-3);
    font-size: 12.5px;
  }
}

.verdict-mark {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: var(--radius-pill);
  background: var(--brand-tint);
  color: var(--brand);
  flex: none;
}

.features {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;

  div {
    padding: 10px 12px;
    border-radius: var(--radius-md);
    background: var(--surface-2);
  }

  dt {
    color: var(--ink-3);
    font-size: 11px;
  }

  dd {
    margin: 2px 0 0;
    font-size: 14px;
    font-weight: 600;
  }
}

.verdict-sum {
  color: var(--ink-2);
  font-size: 13px;
  line-height: 1.7;
  max-width: 68ch;
}

.verdict-env {
  display: flex;
  align-items: center;
  gap: 7px;
  color: var(--ink-3);
  font-size: 11.5px;
}

.verdict-link {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: -4px;
  padding-top: 14px;
  border-top: 1px solid var(--line);
  color: var(--brand);
  font-size: 13px;
  font-weight: 600;

  :deep(svg) {
    margin-left: auto;
    transition: transform 0.18s ease;
  }

  &:hover :deep(svg) {
    transform: translateX(3px);
  }
}

.pair {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 0.9fr);
  gap: 18px;
  align-items: start;
}

.radar-card {
  min-width: 0;
}

.history {
  display: grid;
  gap: 8px;

  li {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    padding: 9px 12px;
    border: 1px solid var(--line);
    border-radius: var(--radius-md);
    background: var(--surface-2);

    &.failed {
      border-color: color-mix(in srgb, var(--trade) 32%, transparent);
    }
  }
}

.h-main {
  display: block;
  min-width: 0;
}

a.h-main:hover .h-date {
  color: var(--brand);
}

.h-date {
  font-size: 12px;
  font-weight: 600;
}

.h-syndrome {
  color: var(--ink-3);
  font-size: 11.5px;
}

.h-state {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  color: var(--brand);

  :deep(svg) {
    flex: none;
  }

  em {
    font-style: normal;
  }
}

li.failed .h-state {
  color: var(--trade);
}

.history-note {
  margin-top: 10px;
  color: var(--ink-3);
  font-size: 11px;
}

.rec-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  align-items: start;
}

@media (max-width: 1080px) {
  .ai-cols {
    grid-template-columns: 1fr;
  }

  .pair {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .features {
    grid-template-columns: repeat(2, 1fr);
  }

  .rec-grid {
    grid-template-columns: 1fr;
  }
}
</style>
