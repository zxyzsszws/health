<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import ProductCard from '@/components/ProductCard.vue';
import { carePlan, examItems, reports } from '@/api/health';
import { findListing } from '@/api/shop';
import type { Product } from '@/types/shop';
import type { ExamItem } from '@/types/health';
import { useReveal } from '@/composables/useReveal';

useReveal();

const route = useRoute();
const id = computed(() => String(route.params.id ?? ''));
const report = computed(() => reports.find((r) => r.id === id.value));
const prevReport = computed(() => {
  const idx = reports.findIndex((r) => r.id === id.value);
  return idx >= 0 ? reports[idx + 1] : undefined;
});

/* 院内完整报告项数较多，本页只导入血脂、血糖、肾功能相关重点项 */
const subsetByReport: Record<string, string[]> = {
  'r-2026q3': examItems.map((i) => i.short),
  'r-2026q1': ['TG', 'HDL-C', 'GLU', 'HGB'],
};
/* 每份报告按当次检测结果存档，示例补上了春季那一次的数值 */
const valueByReport: Record<string, Record<string, { value: string; flag: ExamItem['flag'] }>> = {
  'r-2026q1': {
    TG: { value: '1.78', flag: 'high' },
    'HDL-C': { value: '1.24', flag: 'low' },
    GLU: { value: '5.4', flag: 'normal' },
    HGB: { value: '138', flag: 'normal' },
  },
};
function pickOf(rid?: string): ExamItem[] {
  const keep = (rid && subsetByReport[rid]) || [];
  const over = (rid && valueByReport[rid]) || {};
  return examItems
    .filter((i) => keep.includes(i.short))
    .map((i) => ({ ...i, ...(over[i.short] ?? {}) }));
}

const items = computed(() => pickOf(id.value));
const abnormal = computed(() => items.value.filter((i) => i.flag !== 'normal'));
const reached = computed(() => items.value.filter((i) => i.flag === 'normal'));
const prevItems = computed(() => pickOf(prevReport.value?.id));

type Tab = 'all' | 'abn' | 'ok';
const tab = ref<Tab>('abn');
const shown = computed(() => (tab.value === 'abn' ? abnormal.value : tab.value === 'ok' ? reached.value : items.value));

const open = ref<Record<string, boolean>>({});
const compareOn = ref(false);

const compareRows = computed(() =>
  items.value
    .map((cur) => {
      const prev = prevItems.value.find((x) => x.short === cur.short);
      return prev ? { cur, prev } : null;
    })
    .filter((v): v is { cur: ExamItem; prev: ExamItem } => v !== null)
);

const num = (v: string) => Number.parseFloat(v);
function deltaOf(row: { cur: ExamItem; prev: ExamItem }) {
  const d = num(row.cur.value) - num(row.prev.value);
  if (!Number.isFinite(d)) return null;
  return d;
}
/* 偏离参考范围的方向继续变大时用朱红提示 */
function isWorse(row: { cur: ExamItem; prev: ExamItem }) {
  const d = deltaOf(row);
  if (!d) return false;
  if (row.cur.flag === 'high') return d > 0;
  if (row.cur.flag === 'low') return d < 0;
  return false;
}

const recheck = computed(() => {
  const has = (s: string) => abnormal.value.some((i) => i.short === s);
  const lipid = has('LDL-C') || has('TG') || has('HDL-C');
  return [
    {
      icon: 'drop',
      title: '3 个月后复查血脂四项',
      when: '2026 年 12 月中旬',
      why: lipid ? '本页 LDL-C 与 TG 同时偏高，先按饮食与运动干预一个周期。' : '按年度节奏复查，与上次结果比对趋势。',
    },
    {
      icon: 'bowl-food',
      title: '6 个月内复查尿酸',
      when: '2027 年 3 月前',
      why: has('UA') ? 'UA 高于参考上限，先控制高嘌呤饮食并保证饮水量。' : '本次 UA 在参考范围内，作为代谢项一并随访。',
    },
    {
      icon: 'heartbeat',
      title: '年度随访血压',
      when: '每次体检同步进行',
      why: '档案内血压处于正常高值，家庭读数建议每周留 3 天记录。',
    },
  ];
});

const kitIds = ['sku-footbath', 'sku-goji', 'sku-huangqi'];
const kitProducts = computed(() =>
  kitIds.map((k) => findListing(k)).filter((p): p is Product => Boolean(p))
);

const sources = [
  { icon: 'thermometer', line: '血压：微衡 BP-320 上臂式，蓝牙同步至档案，手动补录 4 条' },
  { icon: 'activity', line: '体重与体脂：泊野体脂秤 S2，双频测量自动写入' },
  { icon: 'file-text', line: '血脂、血糖、尿酸：体检中心报告导入，PDF 原文可查' },
  { icon: 'list-checks', line: '症状与作息：本人手动记录，未做校验' },
];

watch(
  id,
  async () => {
    tab.value = 'abn';
    open.value = {};
    compareOn.value = false;
    await nextTick();
    document.querySelectorAll('.report-page .reveal').forEach((el) => el.classList.add('is-in'));
  },
  { flush: 'post' }
);
</script>

<template>
  <div class="container report-page">
    <nav class="crumbs" aria-label="面包屑">
      <RouterLink to="/health">健康档案</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span>报告详情</span>
    </nav>

    <div v-if="!report" class="card empty">
      <Icon name="file-text" :size="28" />
      <strong>未找到这份报告</strong>
      <span>报告可能已归档，或链接来自其他账号。</span>
      <RouterLink class="btn ghost sm" to="/health">回到健康档案</RouterLink>
    </div>

    <div v-else class="rp-cols">
      <div class="rp-main">
        <section class="card head reveal">
          <header class="head-top">
            <div>
              <p class="eyebrow"><Icon name="file-text" :size="13" />体检报告 · {{ report.id }}</p>
              <h1>{{ report.hospital }}</h1>
              <p class="meta"><span class="num">{{ report.date }}</span> · {{ prevReport ? `上次报告 ${prevReport.date}` : '本年首次体检' }}</p>
            </div>
            <div class="head-count">
              <p><span class="num">{{ report.items }}</span><em>项目数</em></p>
              <p class="bad"><span class="num">{{ abnormal.length }}</span><em>异常数</em></p>
            </div>
          </header>

          <p class="summary">{{ report.summary }}</p>

          <div class="head-acts">
            <button class="btn ghost sm" type="button" :aria-expanded="compareOn" @click="compareOn = !compareOn">
              <Icon name="shuffle" :size="14" />对比上次
            </button>
            <button class="btn ghost sm" type="button" disabled>
              <Icon name="file-text" :size="14" />导出 PDF
            </button>
            <span class="note">演示环境不生成文件。</span>
          </div>

          <Transition name="drop">
            <div v-if="compareOn" class="cmp">
              <h3>{{ prevReport ? `与 ${prevReport.date} 对比` : '对比上次' }}</h3>
              <p v-if="!prevReport" class="note">没有可比的历史报告，本次作为基线。</p>
              <ul v-else>
                <li v-for="row in compareRows" :key="row.cur.short">
                  <span class="chip">{{ row.cur.short }}</span>
                  <span class="cnum num">{{ row.prev.value }}</span>
                  <Icon name="arrow-right" :size="12" />
                  <span class="cnum num" :class="{ trade: row.cur.flag !== 'normal' }">{{ row.cur.value }}</span>
                  <em class="num" :class="{ trade: isWorse(row) }">
                    {{ (deltaOf(row) ?? 0) > 0 ? '+' : '' }}{{ (deltaOf(row) ?? 0).toFixed(2) }}
                  </em>
                </li>
              </ul>
              <p class="note">对比仅在同类项目、同一检测机构时有参考意义。</p>
            </div>
          </Transition>
        </section>

        <section class="card block reveal">
          <header class="block-head">
            <h2>项目明细</h2>
            <p class="sub">重点复核项 {{ items.length }} 条，完整 {{ report.items }} 项以院内报告为准</p>
          </header>

          <div class="seg" role="group" aria-label="项目筛选">
            <button type="button" :class="{ on: tab === 'all' }" @click="tab = 'all'">全部项目 <em class="num">{{ items.length }}</em></button>
            <button type="button" :class="{ on: tab === 'abn' }" @click="tab = 'abn'">仅异常 <em class="num">{{ abnormal.length }}</em></button>
            <button type="button" :class="{ on: tab === 'ok' }" @click="tab = 'ok'">已达标 <em class="num">{{ reached.length }}</em></button>
          </div>

          <ul class="rows">
            <li v-for="it in shown" :key="it.short" class="row" :class="{ abn: it.flag !== 'normal' }">
              <button
                type="button"
                class="row-btn"
                :aria-expanded="Boolean(open[it.short])"
                :aria-controls="`d-${it.short}`"
                @click="open = { ...open, [it.short]: !open[it.short] }"
              >
                <span class="rname">
                  {{ it.name }}
                  <span class="chip">{{ it.short }}</span>
                </span>
                <span class="rval">
                  <b class="num" :class="it.flag !== 'normal' ? 'trade' : 'ink'">{{ it.value }}</b>
                  <i>{{ it.unit }}</i>
                  <Icon :name="open[it.short] ? 'caret-down' : 'caret-right'" :size="12" />
                </span>
              </button>
              <Transition name="drop">
                <div v-if="open[it.short]" :id="`d-${it.short}`" class="rdetail">
                  <dl>
                    <div><dt>参考范围</dt><dd class="num">{{ it.reference }}</dd></div>
                    <div><dt>西医解读</dt><dd>{{ it.western }}</dd></div>
                    <div><dt>中医视角</dt><dd>{{ it.tcm }}</dd></div>
                  </dl>
                  <p class="note">以上解读为资料性参考，不构成诊断结论。</p>
                </div>
              </Transition>
            </li>
          </ul>
          <p v-if="!shown.length" class="note">该筛选下暂无项目。</p>
        </section>

        <section class="card block reveal">
          <header class="block-head">
            <h2>复查建议</h2>
            <p class="sub">由本页异常项推导的示例安排</p>
          </header>
          <ol class="tl">
            <li v-for="r in recheck" :key="r.title">
              <span class="tl-icon"><Icon :name="r.icon" :size="15" /></span>
              <div>
                <p class="tl-title">{{ r.title }}<em>{{ r.when }}</em></p>
                <p class="tl-why">{{ r.why }}</p>
              </div>
            </li>
          </ol>
          <p class="disclaim">以上为示例安排，实际以主诊医生意见为准。</p>
        </section>
      </div>

      <aside class="rp-side">
        <section class="card block reveal">
          <header class="block-head"><h2>关联调理方案</h2></header>
          <ul class="plan">
            <li v-for="g in carePlan.groups" :key="g.title">
              <span class="picon"><Icon :name="g.icon" :size="15" /></span>
              <div>
                <p class="ptitle">{{ g.title }}</p>
                <p v-for="line in g.items.slice(0, 2)" :key="line" class="pline">{{ line }}</p>
              </div>
            </li>
          </ul>
          <RouterLink class="btn ghost sm wide" to="/health">看完整方案</RouterLink>
        </section>

        <section class="card block reveal">
          <header class="block-head">
            <h2>关联商品</h2>
            <p class="sub">按异常主题匹配</p>
          </header>
          <div class="kits">
            <ProductCard v-for="p in kitProducts" :key="p.id" :product="p" compact />
          </div>
          <p class="note">商品不替代治疗，仅按方案配货。</p>
        </section>

        <section class="card block source reveal">
          <header class="block-head"><h2>数据来源</h2></header>
          <ul>
            <li v-for="s in sources" :key="s.line">
              <Icon :name="s.icon" :size="14" /><span>{{ s.line }}</span>
            </li>
          </ul>
          <p class="note">数据仅本机与你的账号可读。</p>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped lang="scss">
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
.head h1 { margin-top: 6px; font-size: 22px; font-weight: 700; letter-spacing: -0.02em; }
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
  .head h1 { font-size: 19px; }
  .head-count { width: 100%; justify-content: flex-start; }
  .tl-title { flex-direction: column; gap: 2px; }
}
</style>
