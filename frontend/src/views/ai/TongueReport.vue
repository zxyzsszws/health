<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import BaseChart from '@/components/Charts/BaseChart.vue';
import ProductCard from '@/components/ProductCard.vue';
import { captureSteps, history, latestAnalysis } from '@/api/ai';
import { carePlan } from '@/api/health';
import { constitutionKits } from '@/api/shop';
import { useCards } from '@/composables/useCards';
import { useCartStore } from '@/stores/cart';
import { useUserStore } from '@/stores/user';
import { useReveal } from '@/composables/useReveal';

useReveal();

const route = useRoute();
const cart = useCartStore();
const user = useUserStore();

const id = computed(() => String(route.params.id ?? ''));
const record = computed(() => history.find((h) => h.id === id.value));
const prevRecord = computed(() => {
  const idx = history.findIndex((h) => h.id === id.value);
  return idx >= 0 ? history[idx + 1] : undefined;
});

/* history 只存了摘要字段，特征与设备环境按记录补全为示例数据 */
const variants: Record<string, { device: string; light: string; summary: string; features?: Partial<typeof latestAnalysis> }> = {
  't-1': { device: latestAnalysis.device, light: latestAnalysis.light, summary: latestAnalysis.summary },
  't-2': {
    device: 'iPhone 13 前置',
    light: '室内台灯，色温偏暖',
    summary:
      '同一体质方向，苔质较上次薄一层，齿痕减轻。置信度低于本周记录，主要因为台灯下色温偏暖，舌色判读余地较小。',
    features: { coatingThickness: '薄腻', toothMark: '轻度', sublingualVein: '平直' },
  },
  't-3': {
    device: '华为 P60 前置',
    light: '窗边自然光，右侧略有阴影',
    summary:
      '苔厚腻为主象，舌体胖大，倾向落在痰湿。彼时作息不规律、夜宵偏多，本次未出现明显气短表述，故未判为气虚兼夹。',
    features: { tongueColor: '淡', coatingColor: '白', coatingThickness: '厚腻', toothMark: '重度', sublingualVein: '中度迂曲' },
  },
};

const detail = computed(() => {
  const rec = record.value;
  const v = rec ? variants[rec.id] : undefined;
  if (!rec || !v || rec.status === 'failed') return undefined;
  const factor = rec.confidence / latestAnalysis.confidence;
  const scores = latestAnalysis.scores.map((s) => ({
    name: s.name,
    score: Math.max(6, Math.min(99, Math.round(s.score * factor))),
  }));
  return {
    ...latestAnalysis,
    ...v.features,
    capturedAt: `2026-${rec.date}`,
    syndrome: rec.syndrome,
    confidence: rec.confidence,
    device: v.device,
    light: v.light,
    summary: v.summary,
    scores,
  };
});

const features = computed(() => {
  const d = detail.value;
  if (!d) return [];
  return [
    { label: '舌色', value: d.tongueColor },
    { label: '舌形', value: d.tongueShape },
    { label: '苔色', value: d.coatingColor },
    { label: '苔质', value: d.coatingThickness },
    { label: '齿痕', value: d.toothMark },
    { label: '舌下络脉', value: d.sublingualVein },
  ];
});

const ranked = computed(() =>
  [...(detail.value?.scores ?? [])].sort((a, b) => b.score - a.score)
);

const delta = computed(() => {
  const d = detail.value;
  if (!d || !prevRecord.value) return null;
  if (prevRecord.value.status === 'failed') return null;
  return Math.round((d.confidence - prevRecord.value.confidence) * 10) / 10;
});

const compareOn = ref(false);

function css(name: string) {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

const radarOption = computed(() => {
  void user.theme;
  const ink2 = css('--ink-2');
  const line = css('--line');
  const brand = css('--chart-1');
  return {
    tooltip: {},
    radar: {
      center: ['50%', '54%'],
      radius: '66%',
      indicator: ranked.value.map((s) => ({ name: s.name, max: 100 })),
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
            value: ranked.value.map((s) => s.score),
            lineStyle: { color: brand, width: 2 },
            itemStyle: { color: brand },
            areaStyle: { color: brand, opacity: 0.16 },
          },
        ],
      },
    ],
  };
});

const kit = computed(() => {
  const s = detail.value?.syndrome ?? '';
  const want = s.includes('气虚') ? 'k1' : s.includes('痰湿') ? 'k2' : 'k1';
  return constitutionKits.find((k) => k.id === want) ?? constitutionKits[0];
});
const kitIds = computed(() => kit.value.products);
const { cards: kitProducts } = useCards(kitIds);

async function addAll() {
  for (const p of kitProducts.value) {
    const ok = await cart.add(p.skuId);
    if (ok) cart.notify(`${p.name} 已加入购物车`);
  }
}

const causes = [
  { title: '光线不足', line: `${captureSteps[2]}。顶灯直射或背光会让舌色整体偏暗。` },
  { title: '舌面未正对镜头', line: `${captureSteps[1]}。舌体收回一半时，特征项无法取样。` },
];

watch(
  id,
  async () => {
    compareOn.value = false;
    await nextTick();
    document.querySelectorAll('.tongue-page .reveal').forEach((el) => el.classList.add('is-in'));
  },
  { flush: 'post' }
);
</script>

<template>
  <div class="container tongue-page">
    <nav class="crumbs" aria-label="面包屑">
      <RouterLink to="/ai/tongue">AI 舌诊</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>报告详情</span>
    </nav>

    <div v-if="!record" class="card empty">
      <Icon name="scan" :size="28" />
      <strong>未找到这份舌象报告</strong>
      <span>记录可能已清理，或链接来自其他账号。</span>
      <RouterLink class="btn ghost sm" to="/ai/tongue">重新拍一张</RouterLink>
    </div>

    <div v-else class="tp-cols">
      <div class="tp-main">
        <section v-if="record.status === 'failed'" class="card fail reveal">
          <span class="fail-icon"><Icon name="warning-circle" :size="26" /></span>
          <h1>本次采集未能判定</h1>
          <p class="fail-meta"><span class="num">{{ record.date }}</span> · 置信度 0 分，未生成体质结论与调理方案。</p>
          <ul class="causes">
            <li v-for="c in causes" :key="c.title">
              <strong>{{ c.title }}</strong>
              <p>{{ c.line }}</p>
            </li>
          </ul>
          <RouterLink class="btn primary sm" to="/ai/tongue">
            <Icon name="camera" :size="14" />重拍一张
          </RouterLink>
        </section>

        <section v-else-if="detail" class="card head reveal">
          <header class="head-top">
            <div>
              <p class="eyebrow"><Icon name="sparkle" :size="13" />舌诊判定结果</p>
              <h1>{{ detail.syndrome }}</h1>
              <p class="meta">
                <Icon name="clock" :size="12" /><span class="num">{{ detail.capturedAt }}</span>
                · {{ detail.device }} · 光线：{{ detail.light }}
              </p>
            </div>
            <div class="conf">
              <p class="conf-num num">{{ detail.confidence }}<em>分</em></p>
              <div class="bar" role="img" :aria-label="`置信度 ${detail.confidence} 分`">
                <span :style="{ width: `${detail.confidence}%` }"></span>
              </div>
              <p class="conf-note">置信度反映取样条件，不代表体质轻重。</p>
            </div>
          </header>

          <div class="head-acts">
            <button class="btn ghost sm" type="button" :aria-expanded="compareOn" @click="compareOn = !compareOn">
              <Icon name="shuffle" :size="14" />对比上次
            </button>
            <RouterLink class="btn primary sm" to="/health">
              <Icon name="list-checks" :size="14" />生成方案
            </RouterLink>
            <span class="note">方案按体质倾向生成，需执业中医师复核。</span>
          </div>

          <Transition name="drop">
            <div v-if="compareOn" class="cmp">
              <p v-if="delta === null" class="note">上一条记录未判定或不存在，暂无可比数据。</p>
              <template v-else>
                <p class="cmp-title">
                  与 {{ prevRecord?.date }} 相比
                  <Icon :name="delta >= 0 ? 'trend-up' : 'trend-down'" :size="14" />
                  <b class="num" :class="delta >= 0 ? 'brand' : 'trade'">{{ delta > 0 ? '+' : '' }}{{ delta }}</b>
                </p>
                <ul>
                  <li>体质判定{{ prevRecord?.syndrome === detail.syndrome ? '方向一致' : `由 ${prevRecord?.syndrome} 变为 ${detail.syndrome}` }}</li>
                  <li>置信度 <span class="num">{{ prevRecord?.confidence }}</span> 分 到 <span class="num">{{ detail.confidence }}</span> 分，取样条件差异是主因。</li>
                </ul>
              </template>
              <p class="note">两次拍摄环境不同，数值差仅作参考。</p>
            </div>
          </Transition>
        </section>

        <section v-if="detail" class="card block reveal">
          <header class="block-head"><h2>舌象特征</h2><p class="sub">六项取样，单一体征不能定性</p></header>
          <dl class="feats">
            <div v-for="f in features" :key="f.label">
              <dt>{{ f.label }}</dt>
              <dd>{{ f.value }}</dd>
            </div>
          </dl>
        </section>

        <section v-if="detail" class="card block reveal">
          <header class="block-head"><h2>九种体质得分</h2><p class="sub">雷达图与排名表同源</p></header>
          <BaseChart :option="radarOption" height="268px" />
          <ul class="bars">
            <li v-for="(s, i) in ranked" :key="s.name" :class="{ lead: i < 4 }">
              <span class="bname">{{ s.name }}</span>
              <span class="btrack"><i :style="i < 4 ? { width: `${s.score}%` } : {}"></i></span>
              <b class="num">{{ s.score }}</b>
            </li>
          </ul>
        </section>

        <section v-if="detail" class="card block reveal">
          <header class="block-head"><h2>判定说明</h2></header>
          <p class="sum">{{ detail.summary }}</p>
          <p class="disclaim">舌诊为中医四诊之一，单一体征不能定性，异常请就医。</p>
        </section>

        <section v-if="detail" class="card block reveal">
          <header class="block-head">
            <h2>调理方案</h2>
            <p class="sub">{{ carePlan.syndrome }} · 更新于 {{ carePlan.updatedAt }}</p>
          </header>
          <ul class="plan">
            <li v-for="g in carePlan.groups" :key="g.title">
              <span class="picon"><Icon :name="g.icon" :size="15" /></span>
              <div>
                <p class="ptitle">{{ g.title }}</p>
                <p v-for="line in g.items" :key="line" class="pline">{{ line }}</p>
              </div>
            </li>
          </ul>

          <div class="shop">
            <header class="shop-head">
              <h3>按方案配货 · {{ kit.name }}</h3>
              <div class="shop-acts">
                <span v-if="cart.toast" class="toast-line">{{ cart.toast }}</span>
                <button class="btn primary sm" type="button" @click="addAll">
                  <Icon name="cart-simple" :size="14" />一键加入
                </button>
              </div>
            </header>
            <div class="kits">
              <ProductCard v-for="p in kitProducts" :key="p.id" :product="p" compact />
            </div>
            <p class="note">商品为食饮与器械，不替代治疗。</p>
          </div>
        </section>
      </div>

      <aside class="tp-side">
        <section class="card block reveal">
          <header class="block-head"><h2>历史记录</h2><p class="sub">共 {{ history.length }} 次拍摄</p></header>
          <ul class="hist">
            <li v-for="h in history" :key="h.id" :class="{ cur: h.id === record.id }">
              <RouterLink :to="`/ai/report/${h.id}`" :aria-current="h.id === record.id ? 'page' : undefined">
                <div>
                  <p class="h-date num">{{ h.date }}</p>
                  <p class="h-syn">{{ h.syndrome }}</p>
                </div>
                <span class="h-badge" :class="h.status === 'failed' ? 'warn' : 'ok'">
                  {{ h.status === 'failed' ? '未判定' : '判定成功' }}
                </span>
              </RouterLink>
            </li>
          </ul>
          <p class="note">失败记录不生成方案，可重拍覆盖。</p>
        </section>

        <section class="card block ask reveal">
          <header class="block-head"><h2>重拍要点</h2></header>
          <ul class="steps">
            <li v-for="(s, i) in captureSteps" :key="s"><span class="num">{{ i + 1 }}</span>{{ s }}</li>
          </ul>
          <RouterLink to="/ai/tongue"><Icon name="camera" :size="15" /><span>回到采集页</span></RouterLink>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped lang="scss">
.tongue-page { display: grid; gap: 16px; }
.crumbs { display: flex; align-items: center; gap: 8px; color: var(--ink-3); font-size: 12.5px; }
.crumbs a:hover { color: var(--brand); }
.crumbs :deep(svg) { width: 10px; }

.tp-cols { display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: 18px; align-items: start; }
.tp-main, .tp-side { display: grid; gap: 18px; min-width: 0; }
.block { padding: 18px 20px; }
.block-head { display: flex; align-items: baseline; justify-content: space-between; gap: 14px; flex-wrap: wrap; margin-bottom: 14px; }
.block-head h2 { font-size: 17px; font-weight: 700; }
.block-head .sub { color: var(--ink-3); font-size: 12px; }
.note { color: var(--ink-3); font-size: 11.5px; line-height: 1.6; }
.disclaim { margin-top: 14px; padding-top: 12px; border-top: 1px dashed var(--line-2); color: var(--ink-3); font-size: 11.5px; }

.head { padding: 20px 22px; }
.head-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 22px; flex-wrap: wrap; }
.eyebrow { display: flex; align-items: center; gap: 6px; color: var(--brand); font-size: 11.5px; font-weight: 600; }
.head h1 { margin-top: 6px; font-size: 26px; font-weight: 700; letter-spacing: -0.02em; }
.meta { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin-top: 6px; color: var(--ink-3); font-size: 12px; }
.conf { width: 190px; }
.conf-num { font-size: 34px; font-weight: 700; line-height: 1; }
.conf-num em { font-style: normal; font-size: 13px; font-weight: 600; color: var(--ink-3); margin-left: 4px; }
.bar { height: 4px; margin-top: 8px; border-radius: var(--radius-pill); background: var(--surface-3); overflow: hidden; }
.bar span { display: block; height: 100%; border-radius: var(--radius-pill); background: var(--brand); transition: width 0.4s var(--ease); }
.conf-note { margin-top: 6px; color: var(--ink-3); font-size: 11px; line-height: 1.5; }
.head-acts { display: flex; align-items: center; gap: 8px; margin-top: 16px; padding-top: 14px; border-top: 1px solid var(--line); }

.cmp { margin-top: 14px; padding: 14px 16px; border: 1px solid var(--brand-line); border-radius: var(--radius-md); background: var(--brand-tint); }
.cmp-title { display: flex; align-items: center; gap: 8px; font-size: 13.5px; font-weight: 600; }
.cmp-title b { font-size: 16px; }
.cmp-title .brand { color: var(--brand); }
.cmp-title .trade { color: var(--trade); }
.cmp ul { display: grid; gap: 6px; margin-top: 10px; }
.cmp li { color: var(--ink-2); font-size: 12.5px; line-height: 1.65; }
.cmp .note { margin-top: 10px; }

.feats { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.feats div { padding: 11px 13px; border-radius: var(--radius-md); background: var(--surface-2); }
.feats dt { color: var(--ink-3); font-size: 11px; }
.feats dd { margin: 3px 0 0; color: var(--ink); font-size: 14px; font-weight: 600; }

.bars { display: grid; gap: 8px; margin-top: 14px; padding-top: 14px; border-top: 1px solid var(--line); }
.bars li { display: flex; align-items: center; gap: 10px; font-size: 12.5px; }
.bname { width: 62px; flex: none; color: var(--ink-2); }
.bars li.lead .bname { color: var(--ink); font-weight: 600; }
.btrack { flex: 1; height: 8px; border-radius: var(--radius-pill); background: var(--surface-3); overflow: hidden; }
.btrack i { display: block; height: 100%; border-radius: var(--radius-pill); background: var(--brand); }
.bars b { width: 30px; text-align: right; color: var(--ink-2); }

.sum { max-width: 74ch; color: var(--ink-2); font-size: 13.5px; line-height: 1.8; }

.plan { display: grid; }
.plan li { display: flex; gap: 12px; padding: 12px 0; border-bottom: 1px solid var(--line); }
.plan li:last-child { border-bottom: 0; }
.picon { display: grid; place-items: center; width: 30px; height: 30px; flex: none; border-radius: var(--radius-sm); background: var(--brand-tint); color: var(--brand); }
.ptitle { font-size: 13.5px; font-weight: 600; }
.pline { margin-top: 2px; color: var(--ink-3); font-size: 12px; line-height: 1.6; }

.shop { margin-top: 16px; padding-top: 16px; border-top: 1px solid var(--line); }
.shop-head { display: flex; align-items: center; justify-content: space-between; gap: 14px; flex-wrap: wrap; margin-bottom: 12px; }
.shop-head h3 { font-size: 15px; font-weight: 700; }
.shop-acts { display: flex; align-items: center; gap: 10px; }
.toast-line { color: var(--brand); font-size: 12px; }
.kits { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.shop .note { margin-top: 12px; }

.hist { display: grid; gap: 8px; }
.hist a {
  display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 10px 12px;
  border: 1px solid var(--line); border-radius: var(--radius-md); background: var(--surface-2);
  transition: border-color 0.2s, background 0.2s;
}
.hist a:hover { border-color: var(--brand-line); background: var(--brand-tint); }
.hist .cur a { border-color: var(--brand-line); }
.h-date { font-size: 12.5px; font-weight: 600; }
.h-syn { color: var(--ink-3); font-size: 11.5px; }
.h-badge { flex: none; padding: 2px 8px; border-radius: var(--radius-chip); font-size: 10.5px; font-weight: 700; }
.h-badge.ok { background: var(--brand-tint); color: var(--brand); }
.h-badge.warn { background: var(--trade-tint); color: var(--trade); }
.hist + .note { margin-top: 12px; }

.fail { display: grid; justify-items: center; gap: 10px; padding: 34px 22px; text-align: center; }
.fail-icon { display: grid; place-items: center; width: 52px; height: 52px; border-radius: var(--radius-pill); background: var(--trade-tint); color: var(--trade); }
.fail h1 { font-size: 21px; font-weight: 700; }
.fail-meta { color: var(--ink-3); font-size: 12.5px; }
.causes { display: grid; gap: 10px; width: min(520px, 100%); margin: 12px 0 6px; text-align: left; }
.causes li { padding: 12px 14px; border: 1px solid var(--line); border-left: 3px solid var(--trade); border-radius: var(--radius-md); background: var(--surface-2); }
.causes strong { font-size: 13.5px; }
.causes p { margin-top: 3px; color: var(--ink-2); font-size: 12.5px; line-height: 1.65; }

.ask { border-color: var(--brand-line); background: var(--brand-tint); }
.steps { display: grid; gap: 8px; }
.steps li { display: flex; gap: 8px; color: var(--ink-2); font-size: 12.5px; line-height: 1.6; }
.steps li .num { color: var(--brand); font-weight: 700; }
.ask a { display: flex; align-items: center; gap: 8px; margin-top: 12px; padding-top: 12px; border-top: 1px solid var(--brand-line); color: var(--brand); font-size: 13px; font-weight: 600; }

.drop-enter-active, .drop-leave-active { transition: opacity 0.2s; }
.drop-enter-from, .drop-leave-to { opacity: 0; }

@media (max-width: 1080px) {
  .tp-cols { grid-template-columns: 1fr; }
  .kits { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

@media (max-width: 640px) {
  .feats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .kits { grid-template-columns: 1fr; }
  .conf { width: 100%; }
}
</style>
