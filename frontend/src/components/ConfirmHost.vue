<script setup lang="ts">
/**
 * 全局确认框宿主，挂在布局层各一次。
 *
 * <p>用法：`if (!(await confirmAction({ title: '删除地址？', danger: true }))) return;`
 * 调用方拿到 Promise<boolean>，控制流与原来的 `window.confirm` 一致。
 */
import Icon from '@/components/Icon.vue';
import AppModal from '@/components/AppModal.vue';
import { settleConfirm, useConfirmState } from '@/composables/useConfirm';

const state = useConfirmState();

function decide(value: boolean) {
  settleConfirm(value);
}
</script>

<template>
  <AppModal
    :open="state.open"
    :title="state.title"
    size="sm"
    @close="decide(false)"
  >
    <div class="confirm-body">
      <p v-if="state.body">{{ state.body }}</p>
      <p v-if="state.detail" class="detail">
        <Icon name="warning-circle" :size="14" />
        <span>{{ state.detail }}</span>
      </p>
    </div>
    <template #footer>
      <button class="btn ghost sm" type="button" @click="decide(false)">
        {{ state.cancelText }}
      </button>
      <button
        class="btn sm"
        :class="state.danger ? 'trade' : 'primary'"
        type="button"
        @click="decide(true)"
      >
        {{ state.confirmText }}
      </button>
    </template>
  </AppModal>
</template>

<style scoped lang="scss">
.confirm-body {
  display: grid;
  gap: 10px;

  p {
    color: var(--ink-2);
    font-size: 13.5px;
    line-height: 1.7;
  }

  .detail {
    display: flex;
    align-items: flex-start;
    gap: 7px;
    padding: 10px 12px;
    border-radius: var(--radius-md);
    background: var(--surface-2);
    color: var(--ink-3);
    font-size: 12.5px;

    :deep(svg) {
      flex: none;
      margin-top: 2px;
      color: var(--trade);
    }
  }
}
</style>
