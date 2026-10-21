<script setup lang="ts">
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { categories } from '@/api/shop';

const router = useRouter();
const openId = ref<string | null>(null);

function go(cat: string, sub?: string) {
  openId.value = null;
  router.push({ path: '/shop/list', query: sub ? { cat, sub } : { cat } });
}
</script>

<template>
  <nav class="rail" aria-label="商品分类" @mouseleave="openId = null">
    <div class="rail-title">
      <Icon name="grid" :size="15" />
      <span>全部商品分类</span>
    </div>
    <ul class="rail-list">
      <li
        v-for="c in categories"
        :key="c.id"
        :class="{ open: openId === c.id }"
        @mouseenter="openId = c.id"
      >
        <button type="button" class="rail-row" @click="go(c.name)">
          <Icon :name="c.icon" :size="16" />
          <span>{{ c.name }}</span>
          <Icon name="caret-right" :size="12" class="caret" />
        </button>

        <Transition name="fly">
          <div v-if="openId === c.id" class="flyout">
            <p class="flyout-lead">{{ c.name.split(' · ')[0] }} 下常见需求</p>
            <ul class="flyout-grid">
              <li v-for="child in c.children" :key="child.name">
                <button type="button" @click="go(c.name, child.name)">
                  <span>{{ child.name }}</span>
                  <em v-if="child.hot">热</em>
                </button>
              </li>
            </ul>
            <div class="flyout-foot">
              <RouterLink to="/ai/tongue">
                <Icon name="scan" :size="15" />
                <span>不确定该买什么，先拍一张舌象</span>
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
