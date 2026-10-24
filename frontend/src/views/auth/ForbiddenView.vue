<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { useUserStore } from '@/stores/user';

/**
 * 角色/权限不足（§2.7）。守卫在 `meta.roles` / `meta.permissions` 不满足时落到这里。
 *
 * 与「路径不存在」刻意区分：404 页说「没有这个页面」，这页说「你这类身份不能看这个页面」，
 * 并且把当前角色亮出来——运维给错角色时，用户截图就能定位，不用翻日志。
 */
const route = useRoute();
const user = useUserStore();

const from = computed(() => (typeof route.query.from === 'string' ? route.query.from : ''));
const roleText = computed(() => (user.roles.length ? user.roles.join(' / ') : '未登录'));
</script>

<template>
  <section class="forbidden">
    <div class="panel">
      <span class="badge"><Icon name="shield-check" :size="26" /></span>
      <h1>当前身份无法访问该页面</h1>
      <p class="lead">这个入口按角色开放。你的角色是 <b>{{ roleText }}</b>，不具备该页面要求的身份。</p>
      <p v-if="from" class="target">目标路径：<code>{{ from }}</code></p>
      <div class="actions">
        <RouterLink class="primary" to="/shop">返回商城首页</RouterLink>
        <RouterLink class="ghost" to="/user">去个人中心</RouterLink>
      </div>
      <p class="hint">如需开通，请联系运营为你的账号授予对应角色（v1.5 无自助申请入口）。</p>
    </div>
  </section>
</template>

<style scoped lang="scss">
.forbidden {
  display: grid;
  place-items: center;
  width: 100%;
  padding: 64px 16px;
}

.panel {
  width: 100%;
  max-width: 520px;
  padding: 40px 32px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);
  text-align: center;
}

.badge {
  display: inline-grid;
  place-items: center;
  width: 56px;
  height: 56px;
  margin-bottom: 18px;
  border-radius: 50%;
  background: var(--surface-3);
  color: var(--brand);
}

h1 {
  margin: 0 0 10px;
  font-size: 22px;
  letter-spacing: 0.01em;
}

.lead {
  margin: 0;
  color: var(--ink-2);
  font-size: 14px;
  line-height: 1.7;

  b {
    color: var(--ink);
  }
}

.target {
  margin: 10px 0 0;
  color: var(--ink-3);
  font-size: 12px;

  code {
    padding: 2px 6px;
    border-radius: 5px;
    background: var(--surface-2);
  }
}

.actions {
  display: flex;
  justify-content: center;
  gap: 12px;
  margin-top: 26px;
  font-size: 14px;

  a {
    padding: 10px 20px;
    border-radius: 999px;
    border: 1px solid transparent;
  }

  .primary {
    background: var(--brand);
    color: var(--on-brand);
  }

  .ghost {
    border-color: var(--line-2);
    color: var(--ink-2);

    &:hover {
      color: var(--brand);
      border-color: var(--brand);
    }
  }
}

.hint {
  margin: 20px 0 0;
  color: var(--ink-3);
  font-size: 12px;
}
</style>
