<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { getProfile, updateProfile } from '@/api/user-api';
import { me } from '@/api/auth';
import { errorMessage } from '@/api/http';
import { dateTime } from '@/utils/format';
import { useUserStore } from '@/stores/user';
import type { UserProfile } from '@/types/api';

/** 会员资料（§4.1.1 / §4.1.2）。只编辑 nickname / gender / birthDate / email。 */
const user = useUserStore();
const profile = ref<UserProfile | null>(null);
const loading = ref(false);
const saving = ref(false);
const error = ref('');
const message = ref('');

const form = reactive({ nickname: '', gender: 0, birthDate: '', email: '' });
const today = new Date().toLocaleDateString('en-CA');
const canEdit = computed(() => user.hasPermission('user:profile:edit'));

async function load() {
  loading.value = true;
  error.value = '';
  try {
    profile.value = await getProfile();
    Object.assign(form, {
      nickname: profile.value.nickname ?? '',
      gender: profile.value.gender ?? 0,
      birthDate: profile.value.birthDate ?? '',
      email: profile.value.email ?? '',
    });
  } catch (e) {
    error.value = errorMessage(e);
  } finally {
    loading.value = false;
  }
}

async function save() {
  if (saving.value || !profile.value) return;
  error.value = '';
  message.value = '';
  const nickname = form.nickname.trim();
  const length = [...nickname].length;
  if (length < 1 || length > 20) {
    error.value = '昵称需为 1–20 个字符';
    return;
  }
  if (form.birthDate && form.birthDate > today) {
    error.value = '出生日期不能晚于今天';
    return;
  }
  saving.value = true;
  try {
    // 空串代表「不改」：后端把 email 空串当清空，所以未填写时根本不传该字段。
    await updateProfile({
      nickname,
      gender: form.gender,
      birthDate: form.birthDate || undefined,
      email: form.email.trim() || undefined,
    });
    await load();
    user.applyProfile(await me());
    message.value = '会员资料已保存';
  } catch (e) {
    error.value = errorMessage(e);
  } finally {
    saving.value = false;
  }
}

onMounted(load);
</script>

<template>
  <section class="profile-page card">
    <header>
      <h1>会员资料</h1>
      <p>头像在页头更换；手机号、积分、等级与注册来源由服务端维护，不可在此修改。</p>
    </header>

    <p v-if="loading" role="status">正在加载资料…</p>
    <p v-if="error" role="alert">
      {{ error }}
      <button class="btn ghost sm" type="button" :disabled="loading || saving" @click="load">重新加载</button>
    </p>
    <p v-if="message" role="status">{{ message }}</p>

    <form v-if="profile" @submit.prevent="save">
      <fieldset :disabled="loading || saving || !canEdit">
        <label>
          昵称（1–20 字）
          <input v-model="form.nickname" required maxlength="20" autocomplete="nickname" />
        </label>
        <label>
          性别
          <select v-model.number="form.gender">
            <option :value="0">未设置</option>
            <option :value="1">男</option>
            <option :value="2">女</option>
          </select>
        </label>
        <label>
          出生日期
          <input v-model="form.birthDate" type="date" :max="today" />
        </label>
        <label>
          邮箱
          <input v-model="form.email" type="email" maxlength="128" autocomplete="email" placeholder="用于账号联系，可留空" />
        </label>
        <p class="hint">留空的出生日期与邮箱保持原值；邮箱需唯一，重复会被服务端拒绝。</p>
        <p v-if="!canEdit" class="hint">当前账号没有编辑资料的权限。</p>
        <button class="btn primary" type="submit" :disabled="!canEdit">{{ saving ? '正在保存…' : '保存资料' }}</button>
      </fieldset>
    </form>

    <dl v-if="profile" class="facts">
      <div><dt>手机号</dt><dd>{{ profile.phone }}</dd></div>
      <div><dt>会员等级</dt><dd>{{ profile.levelName }}</dd></div>
      <div><dt>积分 / 成长值</dt><dd>{{ profile.points }} / {{ profile.growthValue }}</dd></div>
      <div><dt>注册来源</dt><dd>{{ profile.registerSource }}</dd></div>
      <div><dt>最近登录</dt><dd>{{ dateTime(profile.lastLoginAt) }}</dd></div>
      <div><dt>注册时间</dt><dd>{{ dateTime(profile.createdAt) }}</dd></div>
    </dl>
  </section>
</template>

<style scoped lang="scss">
.profile-page {
  display: grid;
  gap: 18px;
  padding: 24px;
}

header p,
.hint,
dt {
  color: var(--ink-3);
  font-size: 13px;
  line-height: 1.8;
}

fieldset {
  display: grid;
  gap: 16px;
  max-width: 520px;
  border: 0;
  padding: 0;
}

label {
  display: grid;
  gap: 8px;
  font-size: 13px;
}

input,
select {
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--surface);
  color: inherit;
}

.facts {
  display: grid;
  gap: 10px;

  div {
    display: flex;
    gap: 20px;
  }

  dt {
    min-width: 96px;
  }
}
</style>
