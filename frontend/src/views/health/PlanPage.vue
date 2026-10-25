<script setup lang="ts">
/**
 * 调理方案（`/health/plan`）。
 *
 * <p>从原 HealthProfile 单页拆出。方案由体质自评生成，这里只展示服务端下发的
 * `adviceGroups` 与关联商品；不推导诊断，也不编造不存在的建议。
 */
import { computed, onMounted, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import * as api from '@/api/health';
import { errorMessage } from '@/api/http';
import type { CarePlan } from '@/types/health';

const plan = ref<CarePlan | null>(null);
const history = ref<CarePlan[]>([]);
const loading = ref(true);
const error = ref('');
const openGroup = ref('');
const showHistory = ref(false);

async function load() {
  loading.value = true;
  error.value = '';
  try {
    const [active, list] = await Promise.all([api.getActiveCarePlan(), api.getCarePlans(1, 10)]);
    plan.value = active;
    history.value = list.records;
    openGroup.value = active?.adviceGroups[0]?.groupCode ?? '';
  } catch (e) {
    error.value = errorMessage(e);
  } finally {
    loading.value = false;
  }
}

onMounted(load);

const others = computed(() => history.value.filter((p) => p.id !== plan.value?.id));

function toggle(code: string) {
  openGroup.value = openGroup.value === code ? '' : code;
}

function priceText(p: CarePlan['products'][number]) {
  if (p.price == null) return '价格暂不可用';
  return `¥${p.price}`;
}

function statusText(p: CarePlan['products'][number]) {
  if (p.offShelf === true) return '已下架';
  if (p.offShelf == null) return '销售状态未知';
  return '在售';
}
</script>

<template>
  <div class="plan-page">
    <p v-if="loading" class="card pad" role="status">正在加载调理方案…</p>
    <p v-else-if="error" class="card pad err" role="alert">
      <Icon name="warning-circle" :size="15" />{{ error }}
      <button class="btn ghost sm" type="button" @click="load">重试</button>
    </p>

    <div v-else-if="!plan" class="card empty">
      <Icon name="leaf" :size="30" />
      <strong>暂无生效中的调理方案</strong>
      <span>完成体质自评后，系统会生成对应的建议分组与关联商品。</span>
      <RouterLink to="/health/assessment" class="btn primary sm">去做体质自评</RouterLink>
    </div>

    <template v-else>
      <section class="card head">
        <div>
          <p class="eyebrow"><Icon name="leaf" :size="13" />生效中的调理方案</p>
          <h2>{{ plan.title }}</h2>
          <p class="sub">
            {{ plan.syndrome || plan.constitutionType || '体质未标注' }} ·
            生效 {{ plan.validFrom || '未设置' }}<template v-if="plan.validTo"> · 到期 {{ plan.validTo }}</template>
          </p>
          <p v-if="plan.summary" class="summary">{{ plan.summary }}</p>
        </div>
        <RouterLink to="/health/assessment" class="btn ghost sm">重新自评</RouterLink>
      </section>

      <div class="cols">
        <section class="card block">
          <header class="block-head">
            <h2>建议分组</h2>
            <span class="sub">{{ plan.adviceGroups.length }} 组</span>
          </header>
          <p v-if="!plan.adviceGroups.length" class="sub">本方案没有下发建议分组。</p>
          <div v-else class="groups">
            <section
              v-for="g in plan.adviceGroups"
              :key="g.groupCode"
              class="group"
              :class="{ open: openGroup === g.groupCode }"
            >
              <button type="button" :aria-expanded="openGroup === g.groupCode" @click="toggle(g.groupCode)">
                <span class="g-icon"><Icon :name="g.icon || 'list-checks'" :size="17" /></span>
                <strong>{{ g.groupTitle }}</strong>
                <em>{{ g.content.length }} 条</em>
                <Icon :name="openGroup === g.groupCode ? 'caret-down' : 'caret-right'" :size="12" />
              </button>
              <ul v-if="openGroup === g.groupCode" class="g-items">
                <li v-for="(line, idx) in g.content" :key="idx">{{ line }}</li>
                <li v-if="g.evidence" class="evidence">依据：{{ g.evidence }}</li>
              </ul>
            </section>
          </div>
          <p class="foot-note">
            <Icon name="warning-circle" :size="14" />
            建议由问卷得分生成，不构成诊断或用药指导。身体不适请及时就医。
          </p>
        </section>

        <aside class="side">
          <section class="card block">
            <header class="block-head">
              <h2>方案对应商品</h2>
              <span class="sub">{{ plan.products.length }} 件</span>
            </header>
            <p v-if="!plan.products.length" class="sub">当前方案暂无关联商品。</p>
            <ul v-else class="products">
              <li v-for="p in plan.products" :key="`${p.productId}:${p.skuId}`">
                <RouterLink :to="`/shop/product/${p.productId}`" class="p-name">
                  {{ p.name || '商品信息暂不可用' }}
                </RouterLink>
                <p v-if="p.reason" class="sub">{{ p.reason }}</p>
                <p class="p-meta">
                  <b class="price num">{{ priceText(p) }}</b>
                  <span>{{ statusText(p) }}</span>
                </p>
              </li>
            </ul>
          </section>

          <section class="card block">
            <header class="block-head">
              <h2>方案记录</h2>
              <button v-if="others.length" class="lnk" type="button" @click="showHistory = !showHistory">
                {{ showHistory ? '收起' : `查看历史（${others.length}）` }}
              </button>
            </header>
            <p v-if="!others.length" class="sub">暂无更早的方案。</p>
            <ul v-else-if="showHistory" class="history">
              <li v-for="h in others" :key="h.id">
                <p class="h-title">{{ h.title }}</p>
                <p class="sub">
                  {{ h.syndrome || h.constitutionType || '体质未标注' }} ·
                  {{ h.status === 'active' ? '生效中' : h.status === 'archived' ? '已归档' : h.status }}
                </p>
                <p class="sub">创建 {{ h.createdAt }}</p>
              </li>
            </ul>
            <p v-else class="sub">共 {{ others.length }} 份历史方案，展开可查看。</p>
            <RouterLink v-if="plan.sourceAnalysisId" :to="`/health/assessment/${plan.sourceAnalysisId}`" class="btn ghost sm wide">
              查看来源体质报告
            </RouterLink>
          </section>
        </aside>
      </div>
    </template>
  </div>
</template>

<style scoped lang="scss">
.plan-page {
  display: grid;
  gap: 16px;
}

.card.pad {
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

.empty {
  display: grid;
  place-items: center;
  gap: 10px;
  padding: 44px 16px;
  text-align: center;
  color: var(--ink-3);

  strong {
    color: var(--ink-2);
    font-size: 15px;
  }

  span {
    max-width: 40ch;
    font-size: 12.5px;
    line-height: 1.7;
  }
}

.head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 18px;
  flex-wrap: wrap;
  padding: 18px 20px;

  h2 {
    margin-top: 4px;
    font-size: 20px;
    font-weight: 700;
  }
}

.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--brand);
  font-size: 11.5px;
  font-weight: 600;
}

.sub {
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.7;
}

.summary {
  margin-top: 8px;
  max-width: 76ch;
  color: var(--ink-2);
  font-size: 13px;
  line-height: 1.75;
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
  align-items: baseline;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;

  h2 {
    font-size: 16px;
    font-weight: 700;
  }
}

.groups {
  display: grid;
  gap: 8px;
}

.group {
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

    :deep(svg:last-child) {
      color: var(--ink-3);
    }
  }
}

.g-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 28px;
  height: 28px;
  border-radius: var(--radius-sm);
  background: var(--brand-tint);
  color: var(--brand);
}

.g-items {
  display: grid;
  gap: 6px;
  padding: 0 14px 14px 52px;
  color: var(--ink-2);
  font-size: 12.5px;
  line-height: 1.7;

  li {
    list-style: disc;
    color: var(--ink-2);
  }

  li::marker {
    color: var(--brand);
  }

  .evidence {
    list-style: none;
    margin-left: -6px;
    padding-top: 6px;
    border-top: 1px dashed var(--line-2);
    color: var(--ink-3);
    font-size: 11.5px;
  }

  .evidence::marker {
    content: '';
  }
}

.foot-note {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  color: var(--ink-3);
  font-size: 11.5px;
  line-height: 1.6;

  :deep(svg) {
    flex: none;
    margin-top: 2px;
  }
}

.products {
  display: grid;
  gap: 12px;

  li {
    padding-bottom: 12px;
    border-bottom: 1px solid var(--line);

    &:last-child {
      border-bottom: 0;
      padding-bottom: 0;
    }
  }
}

.p-name {
  font-size: 13.5px;
  font-weight: 600;

  &:hover {
    color: var(--brand);
  }
}

.p-meta {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-top: 4px;
  color: var(--ink-3);
  font-size: 11.5px;

  .price {
    font-size: 15px;
  }
}

.history {
  display: grid;
  gap: 10px;

  li {
    padding-bottom: 10px;
    border-bottom: 1px solid var(--line);

    &:last-child {
      border-bottom: 0;
      padding-bottom: 0;
    }
  }
}

.h-title {
  font-size: 13px;
  font-weight: 600;
}

.lnk {
  border: 0;
  background: none;
  color: var(--brand);
  font-size: 12.5px;
  cursor: pointer;
}

.btn.wide {
  width: 100%;
  margin-top: 12px;
  justify-content: center;
}

@media (max-width: 1080px) {
  .cols {
    grid-template-columns: 1fr;
  }

  .side {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .side {
    grid-template-columns: 1fr;
  }
}
</style>
