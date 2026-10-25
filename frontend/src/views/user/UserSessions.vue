<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { listSessions, revokeSession } from '@/api/user-api';
import { errorMessage } from '@/api/http';
import { confirmAction } from '@/composables/useConfirm';
import { dateTime } from '@/utils/format';
import { useUserStore } from '@/stores/user';
import type { UserSession } from '@/types/api';

/**
 * 登录会话（§2.6）。撤销只阻止 refresh token 续期，已签发的 access token 在到期前
 * 仍可使用；要立刻退出当前浏览器请用个人中心的「退出登录」。
 */
const user = useUserStore();
const rows = ref<UserSession[]>([]);
const page = ref(1);
const total = ref(0);
const loading = ref(false);
const pending = ref('');
const error = ref('');
const message = ref('');
let request = 0;

const canRevoke = () => user.hasPermission('user:session:revoke');

async function load() {
  const current = ++request;
  loading.value = true;
  error.value = '';
  try {
    const result = await listSessions(page.value);
    if (current !== request) return;
    rows.value = result.records;
    total.value = result.total;
  } catch (e) {
    if (current !== request) return;
    error.value = errorMessage(e);
    rows.value = [];
  } finally {
    if (current === request) loading.value = false;
  }
}

function changePage(next: number) {
  page.value = next;
  void load();
}

async function revoke(row: UserSession) {
  if (pending.value || !canRevoke()) return;
  const ok = await confirmAction({
    title: '撤销这个会话的续期权限？',
    body: row.deviceInfo || '未记录设备信息',
    detail: `IP ${row.ip || '未记录'} · 最近使用 ${dateTime(row.lastUsedAt)}。该设备后续需要重新登录；已签发的 access token 在到期前仍可能可用。`,
    confirmText: '撤销续期',
    danger: true,
  });
  if (!ok) return;
  pending.value = row.id;
  error.value = '';
  message.value = '';
  try {
    await revokeSession(row.id);
    message.value = '已撤销该会话的续期权限';
    await load();
  } catch (e) {
    error.value = errorMessage(e);
  } finally {
    pending.value = '';
  }
}

onMounted(load);
</script>

<template>
  <section class="sessions-page">
    <header>
      <h1>登录会话</h1>
      <p>
        仅展示本人会话。撤销只阻止 refresh token 续期，已签发的 access token 在到期前仍可能可用；
        要退出当前浏览器请使用页头的「退出登录」。
      </p>
    </header>

    <p v-if="error" role="alert">
      {{ error }}
      <button class="btn ghost sm" type="button" @click="load">重试</button>
    </p>
    <p v-if="message" role="status">{{ message }}</p>

    <p v-if="loading" role="status">正在加载会话…</p>
    <p v-else-if="!rows.length && !error" class="card item empty">暂无会话记录。</p>

    <article v-for="row in rows" v-else :key="row.id" class="card item">
      <div class="meta">
        <h2>{{ row.deviceInfo || '未记录设备信息' }}</h2>
        <p>IP：{{ row.ip || '未记录' }}</p>
        <p>创建 {{ dateTime(row.createdAt) }} · 最近使用 {{ dateTime(row.lastUsedAt) }}</p>
        <p>续期到期 {{ dateTime(row.expiresAt) }} · {{ row.revokedAt ? `已撤销 ${dateTime(row.revokedAt)}` : '未撤销' }}</p>
      </div>
      <button
        v-if="!row.revokedAt && canRevoke()"
        class="btn ghost sm"
        type="button"
        :disabled="!!pending"
        @click="revoke(row)"
      >
        {{ pending === row.id ? '正在撤销…' : '撤销续期' }}
      </button>
    </article>

    <nav class="pager" aria-label="分页">
      <button class="btn ghost sm" type="button" :disabled="page <= 1 || loading" @click="changePage(page - 1)">上一页</button>
      <span>第 {{ page }} 页 · 共 {{ total }} 条</span>
      <button class="btn ghost sm" type="button" :disabled="page * 20 >= total || loading" @click="changePage(page + 1)">下一页</button>
    </nav>
  </section>
</template>

<style scoped lang="scss">
.sessions-page {
  display: grid;
  gap: 16px;
}

header p,
.item p,
.pager span {
  color: var(--ink-3);
  font-size: 13px;
  line-height: 1.8;
}

.item {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
  padding: 20px;
}

.meta {
  flex: 1;
  min-width: 220px;
}

h2 {
  font-size: 16px;
  overflow-wrap: anywhere;
}

.empty {
  display: block;
}

.pager {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
}
</style>
