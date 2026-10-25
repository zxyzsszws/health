<script setup lang="ts">
/**
 * 通用弹窗。
 *
 * <p>为什么自己写：项目里原来没有任何弹窗组件，地址编辑、体征录入、头像更换都在页面内
 * 展开一段表单，把页面越拉越长。这里只做最小可用集：Teleport 到 body、遮罩、Esc 关闭、
 * 焦点困在弹窗内、关闭后焦点回到触发元素、打开时锁滚动。
 *
 * <p>层级用 `modalStack` 管理：确认框可以叠在普通弹窗上，只有栈顶那层响应 Esc。
 */
import { nextTick, onBeforeUnmount, ref, watch } from 'vue';
import Icon from '@/components/Icon.vue';
import { isTopModal, popModal, pushModal } from '@/composables/modalStack';

const props = withDefaults(
  defineProps<{
    open: boolean;
    title: string;
    /** 标题下方的说明，一句就够 */
    description?: string;
    /** sm≈420 / md≈560 / lg≈760 */
    size?: 'sm' | 'md' | 'lg';
    /** 点遮罩是否关闭；表单类弹窗保持 true，上传中可在调用方用 busy 拦住 */
    closeOnOverlay?: boolean;
  }>(),
  { description: '', size: 'md', closeOnOverlay: true }
);

const emit = defineEmits<{ close: [] }>();

const id = Symbol('modal');
const panel = ref<HTMLElement | null>(null);
const titleId = `modal-title-${Math.random().toString(36).slice(2, 9)}`;
let previousFocus: HTMLElement | null = null;

const FOCUSABLE = [
  'a[href]',
  'button:not([disabled])',
  'input:not([disabled]):not([type="hidden"])',
  'select:not([disabled])',
  'textarea:not([disabled])',
  '[tabindex]:not([tabindex="-1"])',
].join(',');

function focusables(): HTMLElement[] {
  if (!panel.value) return [];
  return Array.from(panel.value.querySelectorAll<HTMLElement>(FOCUSABLE)).filter(
    (el) => el.offsetParent !== null || el === document.activeElement
  );
}

function onKeydown(event: KeyboardEvent) {
  if (!isTopModal(id)) return;
  if (event.key === 'Escape') {
    event.stopPropagation();
    emit('close');
    return;
  }
  if (event.key !== 'Tab') return;
  const items = focusables();
  if (!items.length) {
    event.preventDefault();
    return;
  }
  const first = items[0];
  const last = items[items.length - 1];
  const active = document.activeElement;
  if (event.shiftKey && (active === first || !panel.value?.contains(active))) {
    event.preventDefault();
    last.focus();
  } else if (!event.shiftKey && active === last) {
    event.preventDefault();
    first.focus();
  }
}

/** 打开时记住触发元素，关闭时把焦点还回去；同时锁住 body 滚动。 */
let locked = false;
function lock() {
  if (locked) return;
  document.body.style.overflow = 'hidden';
  locked = true;
}
function unlock() {
  if (!locked) return;
  document.body.style.overflow = '';
  locked = false;
}

watch(
  () => props.open,
  async (open) => {
    if (open) {
      previousFocus = document.activeElement as HTMLElement | null;
      pushModal(id);
      document.addEventListener('keydown', onKeydown, true);
      lock();
      await nextTick();
      // 优先聚焦第一个输入控件，没有就聚焦面板本身，避免读屏落到遮罩上
      const target = panel.value?.querySelector<HTMLElement>(
        'input:not([type="hidden"]):not([disabled]), select, textarea'
      );
      (target ?? panel.value)?.focus();
    } else {
      document.removeEventListener('keydown', onKeydown, true);
      popModal(id);
      unlock();
      previousFocus?.focus?.();
      previousFocus = null;
    }
  },
  { immediate: true }
);

onBeforeUnmount(() => {
  document.removeEventListener('keydown', onKeydown, true);
  popModal(id);
  unlock();
});

function onOverlay() {
  if (props.closeOnOverlay && isTopModal(id)) emit('close');
}
</script>

<template>
  <Teleport to="body">
    <Transition name="modal">
      <div v-if="open" class="modal-layer">
        <div class="modal-scrim" @click="onOverlay"></div>
        <div
          ref="panel"
          class="modal-panel"
          :class="`size-${size}`"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="titleId"
          tabindex="-1"
        >
          <header class="modal-head">
            <div class="modal-heading">
              <h2 :id="titleId">{{ title }}</h2>
              <p v-if="description">{{ description }}</p>
            </div>
            <button class="modal-x" type="button" aria-label="关闭" @click="emit('close')">
              <Icon name="x" :size="17" />
            </button>
          </header>
          <div class="modal-body">
            <slot />
          </div>
          <footer v-if="$slots.footer" class="modal-foot">
            <slot name="footer" />
          </footer>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped lang="scss">
.modal-layer {
  position: fixed;
  inset: 0;
  z-index: 200;
  display: grid;
  place-items: center;
  padding: 24px 16px;
  overflow-y: auto;
}

.modal-scrim {
  position: fixed;
  inset: 0;
  background: var(--scrim);
  backdrop-filter: blur(2px);
}

.modal-panel {
  position: relative;
  display: flex;
  flex-direction: column;
  width: 100%;
  max-height: min(88dvh, 900px);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
  box-shadow: var(--shadow-md);
  outline: none;

  &.size-sm {
    max-width: 420px;
  }

  &.size-md {
    max-width: 560px;
  }

  &.size-lg {
    max-width: 760px;
  }
}

.modal-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  padding: 18px 20px 14px;
  border-bottom: 1px solid var(--line);
}

.modal-heading {
  display: grid;
  gap: 4px;
  min-width: 0;

  h2 {
    font-size: 17px;
    font-weight: 700;
    letter-spacing: -0.01em;
  }

  p {
    color: var(--ink-3);
    font-size: 12.5px;
    line-height: 1.6;
  }
}

.modal-x {
  display: grid;
  place-items: center;
  flex: none;
  width: 30px;
  height: 30px;
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--ink-3);
  cursor: pointer;

  &:hover {
    background: var(--surface-2);
    color: var(--ink);
  }
}

.modal-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 18px 20px;
}

.modal-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  padding: 14px 20px;
  border-top: 1px solid var(--line);
  background: var(--surface-2);
  border-radius: 0 0 var(--radius-card) var(--radius-card);
}

.modal-enter-active,
.modal-leave-active {
  transition: opacity 0.18s ease;
}

.modal-enter-active .modal-panel,
.modal-leave-active .modal-panel {
  transition: transform 0.22s var(--ease), opacity 0.18s ease;
}

.modal-enter-from,
.modal-leave-to {
  opacity: 0;
}

.modal-enter-from .modal-panel,
.modal-leave-to .modal-panel {
  transform: translateY(8px) scale(0.985);
  opacity: 0;
}

@media (max-width: 560px) {
  .modal-layer {
    align-items: end;
    padding: 0;
  }

  .modal-panel {
    max-width: none;
    max-height: 92dvh;
    border-radius: var(--radius-card) var(--radius-card) 0 0;
  }
}
</style>
