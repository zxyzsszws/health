<script setup lang="ts">
/**
 * 健康专区外壳（`/health/*`）。
 *
 * <p>原来 `/health` 是一个单页塞了 7 个 section（档案、趋势、体征明细、体检异常、调理方案、
 * 方案商品、报告历史），页面很长且无法直达。这里改成父级布局 + 5 个子路由：
 * 概览 / 档案 / 体征 / 报告 / 方案，体质自评并入 `/health/assessment`。
 *
 * <p>左侧子导航在窄屏收成横向滚动条，与个人中心保持同一套交互。
 */
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';

const route = useRoute();

const items = [
  { label: '概览', icon: 'grid', to: '/health', exact: true },
  { label: '健康档案', icon: 'file-text', to: '/health/profile' },
  { label: '体征记录', icon: 'pulse', to: '/health/vitals' },
  { label: '体检报告', icon: 'list-checks', to: '/health/reports' },
  { label: '调理方案', icon: 'leaf', to: '/health/plan' },
  { label: '体质自评', icon: 'scan', to: '/health/assessment' },
];

const current = computed(() => {
  const path = route.path;
  // 报告详情 / 自评报告都属于各自的列表页，子导航保持高亮
  const match = [...items]
    .sort((a, b) => b.to.length - a.to.length)
    .find((item) => path === item.to || path.startsWith(`${item.to}/`));
  return match?.to ?? '/health';
});

const isOn = (to: string) => current.value === to;
</script>

<template>
  <div class="container health-shell">
    <header class="shell-head">
      <div>
        <p class="eyebrow"><Icon name="heartbeat" :size="14" />健康专区</p>
        <h1>健康管理</h1>
        <p class="lead">档案、体征、体检报告与调理方案按功能分区；所有记录仅本人可见。</p>
      </div>
      <aside class="disclaim">
        <Icon name="warning-circle" :size="14" />
        <span>数据用于日常健康管理，不构成诊断。指标异常请及时就医。</span>
      </aside>
    </header>

    <div class="shell-grid">
      <nav class="shell-nav" aria-label="健康专区导航">
        <RouterLink
          v-for="item in items"
          :key="item.to"
          :to="item.to"
          class="nav-row"
          :class="{ on: isOn(item.to) }"
          :aria-current="isOn(item.to) ? 'page' : undefined"
        >
          <Icon :name="item.icon" :size="15" />
          <span>{{ item.label }}</span>
        </RouterLink>
      </nav>

      <main class="shell-main">
        <RouterView />
      </main>
    </div>
  </div>
</template>

<style scoped lang="scss">
.health-shell {
  display: grid;
  gap: 16px;
  padding-top: 4px;
}

.shell-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;

  h1 {
    margin-top: 4px;
    font-size: 24px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }

  .lead {
    margin-top: 4px;
    color: var(--ink-3);
    font-size: 13px;
  }
}

.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--brand);
  font-size: 12px;
  font-weight: 600;
}

.disclaim {
  display: flex;
  align-items: center;
  gap: 7px;
  max-width: 340px;
  padding: 9px 12px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: var(--surface-2);
  color: var(--ink-3);
  font-size: 11.5px;
  line-height: 1.5;

  :deep(svg) {
    flex: none;
    color: var(--trade);
  }
}

.shell-grid {
  display: grid;
  grid-template-columns: 208px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.shell-nav {
  position: sticky;
  top: 60px;
  display: grid;
  gap: 1px;
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
}

.nav-row {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 12px;
  border-radius: var(--radius-sm);
  color: var(--ink-2);
  font-size: 13.5px;

  :deep(svg) {
    flex: none;
    color: var(--ink-3);
  }

  &:hover {
    background: var(--surface-2);
    color: var(--brand);

    :deep(svg) {
      color: var(--brand);
    }
  }

  &.on {
    background: var(--brand-tint);
    color: var(--brand);
    font-weight: 600;

    :deep(svg) {
      color: var(--brand);
    }
  }
}

.shell-main {
  min-width: 0;
}

@media (max-width: 900px) {
  .shell-grid {
    grid-template-columns: 1fr;
  }

  .shell-nav {
    position: static;
    display: flex;
    gap: 6px;
    overflow-x: auto;
    padding: 6px;
    scrollbar-width: thin;

    .nav-row {
      flex: none;
      padding: 7px 14px;
      border: 1px solid var(--line);
      border-radius: var(--radius-pill);
      white-space: nowrap;
    }
  }

  .disclaim {
    max-width: none;
  }
}
</style>
