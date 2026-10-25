<script setup lang="ts">
/**
 * 体检报告列表（`/health/reports`）。
 *
 * <p>原页面把「最新体检异常项」和「报告历史」拆在两栏里，列表本身只能翻页看 5 条。
 * 这里改成独立列表页：一眼看到全部报告与异常项数，详情与录入各自有路由。
 */
import { computed, onMounted, ref } from 'vue';
import Icon from '@/components/Icon.vue';
import * as api from '@/api/health';
import { errorMessage } from '@/api/http';
import type { ExamReportCard, HealthProfile } from '@/types/health';

const reports = ref<ExamReportCard[]>([]);
const total = ref(0);
const page = ref(1);
const PAGE_SIZE = 10;
const loading = ref(true);
const error = ref('');
const profile = ref<HealthProfile | null>(null);

async function load() {
  loading.value = true;
  error.value = '';
  try {
    const result = await api.getExamReports(page.value, PAGE_SIZE);
    reports.value = result.records;
    total.value = result.total;
  } catch (e) {
    error.value = errorMessage(e);
    reports.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

async function loadProfile() {
  try {
    profile.value = await api.getHealthProfile();
  } catch {
    profile.value = null;
  }
}

onMounted(() => {
  void loadProfile();
  void load();
});

const canWrite = computed(() => profile.value?.status === 'active');
const pages = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)));
const abnormalTotal = computed(() => reports.value.reduce((sum, r) => sum + r.abnormalCount, 0));

function changePage(next: number) {
  page.value = next;
  void load();
}
</script>

<template>
  <div class="rp">
    <section class="head">
      <div>
        <h2>体检报告</h2>
        <p class="sub">
          共 {{ total }} 份报告<template v-if="abnormalTotal"> · 当前页 {{ abnormalTotal }} 项异常</template>。
          仅支持手工录入指标项，PDF 导出与自动解析尚未开放。
        </p>
      </div>
      <RouterLink
        v-if="canWrite || !profile"
        to="/health/reports/new"
        class="btn primary sm"
      >
        <Icon name="plus" :size="14" />录入报告
      </RouterLink>
      <span v-else class="btn ghost sm disabled" title="需先建立生效中的健康档案">录入报告</span>
    </section>

    <p v-if="loading" class="card pad" role="status">正在加载报告…</p>
    <p v-else-if="error" class="card pad err" role="alert">
      <Icon name="warning-circle" :size="15" />{{ error }}
      <button class="btn ghost sm" type="button" @click="load">重试</button>
    </p>
    <div v-else-if="!reports.length" class="card empty">
      <Icon name="file-text" :size="30" />
      <strong>还没有体检报告</strong>
      <span>录入一次体检结果，可查看异常项解读与指标对比。</span>
      <RouterLink v-if="canWrite || !profile" to="/health/reports/new" class="btn primary sm">录入第一份报告</RouterLink>
    </div>

    <ul v-else class="list">
      <li v-for="r in reports" :key="r.id" class="card item">
        <RouterLink :to="`/health/reports/${r.id}`" class="item-main">
          <div class="item-head">
            <p class="date">{{ r.reportDate }}</p>
            <p class="hosp">{{ r.hospital || '机构未填写' }}</p>
            <span class="chip">{{ r.source === 'manual' ? '手工录入' : r.source }}</span>
          </div>
          <p class="sum">{{ r.summary || '暂无摘要' }}</p>
          <p class="meta">
            <span>{{ r.itemCount }} 项指标</span>
            <em :class="{ bad: r.abnormalCount > 0 }">{{ r.abnormalCount }} 项异常</em>
            <span v-if="r.reportNo" class="num">编号 {{ r.reportNo }}</span>
          </p>
        </RouterLink>
        <div class="item-act">
          <RouterLink :to="`/health/reports/${r.id}`" class="btn ghost sm">查看详情</RouterLink>
        </div>
      </li>
    </ul>

    <nav v-if="total > PAGE_SIZE" class="pager" aria-label="分页">
      <button class="btn ghost sm" type="button" :disabled="page <= 1 || loading" @click="changePage(page - 1)">上一页</button>
      <span>{{ page }} / {{ pages }}</span>
      <button class="btn ghost sm" type="button" :disabled="page >= pages || loading" @click="changePage(page + 1)">下一页</button>
    </nav>
  </div>
</template>

<style scoped lang="scss">
.rp {
  display: grid;
  gap: 14px;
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

.btn.disabled {
  opacity: 0.55;
  cursor: not-allowed;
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
    font-size: 12.5px;
  }
}

.list {
  display: grid;
  gap: 10px;
}

.item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 18px;

  &:hover {
    border-color: var(--brand-line);
  }
}

.item-main {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.item-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-wrap: wrap;

  .date {
    font-size: 14.5px;
    font-weight: 700;
  }

  .hosp {
    color: var(--ink-2);
    font-size: 13px;
  }
}

.sum {
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.6;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  color: var(--ink-3);
  font-size: 11.5px;

  em {
    font-style: normal;
    color: var(--brand);

    &.bad {
      color: var(--trade);
      font-weight: 600;
    }
  }
}

.item-act {
  flex: none;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  color: var(--ink-3);
  font-size: 12px;
}

@media (max-width: 640px) {
  .item {
    align-items: flex-start;
    flex-direction: column;
  }

  .sum {
    white-space: normal;
  }
}
</style>
