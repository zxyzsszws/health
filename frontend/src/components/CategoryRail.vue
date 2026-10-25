<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { allCategories, cachedCategories } from '@/api/catalog';
import type { CategoryNodeVO } from '@/types/shop-api';

/**
 * 分类侧栏（API接口文档.md §4.2.4）。分类 id/名称全部来自 `GET /product-category/tree`，
 * 跳转带的是**分类 id**而不是名字——列表页的筛选是服务端 `categoryId`。
 *
 * 服务端 icon 只有一级有值且是 `tea-hot/leaf/flame/activity` 这类语义名，Icon 组件不认识
 * 的会回落到默认图标，这里做一次映射，避免整列变成同一个方块。
 */
const router = useRouter();
const openId = ref<string | null>(null);
const nodes = ref<CategoryNodeVO[]>(cachedCategories());

const ICONS: Record<string, string> = {
  'tea-hot': 'tea-hot',
  leaf: 'leaf',
  flame: 'flame',
  activity: 'activity',
};

function iconOf(node: CategoryNodeVO): string {
  return (node.icon && ICONS[node.icon]) || 'grid';
}

/** 只展示一级分类；「其他」是兜底分类，放在侧栏会显得莫名其妙，这里跳过。 */
const roots = ref<CategoryNodeVO[]>([]);

function go(catId: string, subId?: string) {
  openId.value = null;
  router.push({ path: '/shop/list', query: subId ? { cat: catId, sub: subId } : { cat: catId } });
}

onMounted(async () => {
  try {
    const list = await allCategories();
    nodes.value = list;
    roots.value = list.filter((n) => n.level === 1 && n.name !== '其他');
  } catch {
    // 分类拉取失败不阻塞首页：侧栏留空，Banner 与楼层照常
  }
});
</script>

<template>
  <nav class="rail" aria-label="商品分类" @mouseleave="openId = null">
    <div class="rail-title">
      <Icon name="grid" :size="15" />
      <span>全部商品分类</span>
    </div>
    <ul class="rail-list">
      <li
        v-for="c in roots"
        :key="c.id"
        :class="{ open: openId === c.id }"
        @mouseenter="openId = c.id"
      >
        <button type="button" class="rail-row" @click="go(c.id)">
          <Icon :name="iconOf(c)" :size="16" />
          <span>{{ c.name }}</span>
          <Icon name="caret-right" :size="12" class="caret" />
        </button>

        <Transition name="fly">
          <div v-if="openId === c.id" class="flyout">
            <p class="flyout-lead">{{ c.name }} 下常见需求</p>
            <ul class="flyout-grid">
              <li v-for="child in c.children ?? []" :key="child.id">
                <button type="button" @click="go(c.id, child.id)">
                  <span>{{ child.name }}</span>
                  <em v-if="child.isHot">热</em>
                </button>
              </li>
            </ul>
            <div class="flyout-foot">
              <RouterLink to="/health/assessment">
                <Icon name="scan" :size="15" />
                <span>了解体质倾向，可先完成九维问卷</span>
              </RouterLink>
            </div>
          </div>
        </Transition>
      </li>
    </ul>
    <button class="rail-more" type="button" @click="router.push('/shop/list')">
      全部分类与品牌
      <Icon name="arrow-right" :size="14" />
    </button>
  </nav>
</template>

<style scoped lang="scss">
.rail {
  position: relative;
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 8px 0;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
  overflow: visible;
}

.rail-title {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 4px 16px 10px;
  font-size: 13px;
  font-weight: 700;
  color: var(--ink-2);

  :deep(svg) {
    color: var(--brand);
  }
}

.rail-list {
  flex: 1;
}

.rail-row {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 7px 16px;
  border: 0;
  background: none;
  color: var(--ink);
  font-size: 13.5px;
  text-align: left;
  cursor: pointer;

  :deep(svg):first-child {
    color: var(--ink-3);
    flex: none;
  }

  .caret {
    margin-left: auto;
    opacity: 0;
  }

  span {
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
}

li.open {
  .rail-row {
    background: var(--brand-tint);
    color: var(--brand);

    :deep(svg) {
      color: var(--brand);
    }

    .caret {
      opacity: 1;
    }
  }

  .flyout {
    opacity: 1;
    transform: none;
    pointer-events: auto;
  }
}

.flyout {
  position: absolute;
  top: -1px;
  left: calc(100% + 10px);
  z-index: 50;
  width: 380px;
  padding: 18px 20px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
  box-shadow: var(--shadow-md);
  opacity: 0;
  transform: translateX(-6px);
  pointer-events: none;
  transition: opacity 0.18s var(--ease), transform 0.18s var(--ease);
}

.flyout-lead {
  margin-bottom: 12px;
  color: var(--ink-3);
  font-size: 12px;
}

.flyout-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 6px;

  button {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    padding: 7px 10px;
    border: 1px solid transparent;
    border-radius: var(--radius-sm);
    background: var(--surface-2);
    font-size: 13px;
    cursor: pointer;

    em {
      font-style: normal;
      color: var(--trade);
      font-size: 11px;
    }

    &:hover {
      border-color: var(--brand-line);
      color: var(--brand);
      background: var(--brand-tint);
    }
  }
}

.flyout-foot {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line);

  a {
    display: flex;
    align-items: center;
    gap: 8px;
    color: var(--brand);
    font-size: 13px;

    :deep(svg) {
      flex: none;
    }
  }
}

.rail-more {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 6px 12px 2px;
  padding: 8px 0;
  border: 0;
  border-top: 1px solid var(--line);
  background: none;
  color: var(--ink-3);
  font-size: 12.5px;
  cursor: pointer;

  &:hover {
    color: var(--brand);
  }
}

.fly-enter-active,
.fly-leave-active {
  transition: opacity 0.16s, transform 0.16s;
}

.fly-enter-from,
.fly-leave-to {
  opacity: 0;
  transform: translateX(-6px);
}

@media (max-width: 1080px) {
  .rail {
    display: none;
  }
}
</style>
