<script setup lang="ts">
import { computed, ref } from 'vue';
import { http, errorMessage } from '@/api/http';
import * as authApi from '@/api/auth';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import AppModal from '@/components/AppModal.vue';
import { useUserStore } from '@/stores/user';
import { useReveal } from '@/composables/useReveal';

/**
 * 个人中心外壳。
 *
 * <p>侧栏从 13 项压到 9 项：优惠券、联系客服、意见反馈三个「本期未开通」的占位行删掉——
 * 灰掉的行只会让人以为功能坏了，不如不出现。健康组的三个链接改指 `/health/*` 的真实子页面
 * （原来两个都指 `/health`，点哪个看起来都一样）。
 *
 * <p>换头像原来是页头里的一个 `<label>` 包 `input[type=file]`，点下去直接弹系统文件框，
 * 选错文件没有任何确认余地。这里改成弹窗：先选图、看预览、再上传。
 */
useReveal();

const route = useRoute();
const router = useRouter();
const user = useUserStore();

const avatarOpen = ref(false);
const uploading = ref(false);
const uploadError = ref('');
const previewUrl = ref('');
const pickedFile = ref<File | null>(null);

const firstChar = computed(() => (user.nickname || user.account || '海').charAt(0));
const childTitle = computed(() => (route.meta.title as string) || '账户总览');

type NavItem = {
  label: string;
  icon: string;
  to: string;
  badge?: number;
  exact?: boolean;
};

const groups: { title: string; items: NavItem[] }[] = [
  {
    title: '我的账户',
    items: [
      { label: '总览', icon: 'user-circle', to: '/user', exact: true },
      { label: '会员资料', icon: 'file-text', to: '/user/profile' },
      { label: '登录会话', icon: 'shield-check', to: '/user/sessions' },
    ],
  },
  {
    title: '交易',
    items: [
      { label: '我的订单', icon: 'package', to: '/user/orders' },
      { label: '我的收藏', icon: 'star', to: '/user/favorites' },
      { label: '地址管理', icon: 'map-pin', to: '/user/addresses' },
    ],
  },
  {
    title: '健康',
    items: [
      { label: '健康档案', icon: 'pulse', to: '/health/profile' },
      { label: '体征记录', icon: 'heartbeat', to: '/health/vitals' },
      { label: '调理方案', icon: 'leaf', to: '/health/plan' },
    ],
  },
];

const flatLinks = groups.flatMap((g) => g.items);

function isActive(item: NavItem): boolean {
  const p = route.path;
  if (item.exact) return p === item.to;
  return p === item.to || p.startsWith(`${item.to}/`);
}

/* ---------- 头像 ---------- */
function openAvatar() {
  uploadError.value = '';
  pickedFile.value = null;
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value);
  previewUrl.value = '';
  avatarOpen.value = true;
}

function closeAvatar() {
  if (uploading.value) return;
  avatarOpen.value = false;
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value);
  previewUrl.value = '';
  pickedFile.value = null;
}

function pickFile(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) return;
  uploadError.value = '';
  if (!/^image\/(jpeg|png)$/.test(file.type)) {
    uploadError.value = '只支持 JPG 或 PNG 图片';
    return;
  }
  if (file.size > 5 * 1024 * 1024) {
    uploadError.value = '头像不能超过 5 MiB';
    return;
  }
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value);
  previewUrl.value = URL.createObjectURL(file);
  pickedFile.value = file;
}

async function uploadAvatar() {
  const file = pickedFile.value;
  if (!file) return;
  uploading.value = true;
  uploadError.value = '';
  try {
    const form = new FormData();
    form.append('file', file);
    await http.post('/v1/user/media/avatar', form, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    user.applyProfile(await authApi.me());
    closeAvatar();
  } catch (error) {
    uploadError.value = errorMessage(error);
  } finally {
    uploading.value = false;
  }
}

async function logout() {
  await user.logout();
  router.push('/shop');
}
</script>

<template>
  <div class="container uc">
    <nav class="crumbs" aria-label="面包屑">
      <RouterLink to="/user">个人中心</RouterLink>
      <Icon name="caret-right" :size="12" />
      <span class="cur">{{ childTitle }}</span>
    </nav>

    <header class="uc-head card reveal">
      <div class="id">
        <span class="avatar" aria-hidden="true">
          <img v-if="user.profile?.avatarUrl" :src="user.profile.avatarUrl" alt="" />
          <template v-else>{{ firstChar }}</template>
        </span>
        <div class="id-main">
          <p class="nick">{{ user.nickname }}</p>
          <div class="id-meta">
            <span class="chip"><Icon name="crown" :size="12" />{{ user.level }}</span>
            <span class="pts">积分 <b class="num">{{ user.points }}</b></span>
            <span class="acct">{{ user.account }}</span>
          </div>
        </div>
      </div>
      <div class="head-right">
        <button
          v-if="user.hasPermission('user:profile:edit')"
          class="btn ghost sm"
          type="button"
          @click="openAvatar"
        >
          更换头像
        </button>
        <button class="btn ghost sm" type="button" @click="logout">退出登录</button>
        <p class="muted">退出后需重新验证手机号才能查看账号数据</p>
      </div>
    </header>

    <div class="uc-grid">
      <aside class="uc-side">
        <nav class="side-groups" aria-label="个人中心导航">
          <section v-for="g in groups" :key="g.title" class="nav-group">
            <h3>{{ g.title }}</h3>
            <div class="group-rows">
              <RouterLink
                v-for="it in g.items"
                :key="it.label"
                :to="it.to"
                class="row"
                :class="{ on: isActive(it) }"
                :aria-current="isActive(it) ? 'page' : undefined"
              >
                <Icon :name="it.icon" :size="15" />
                <span class="row-label">{{ it.label }}</span>
                <span v-if="it.badge" class="row-badge num">{{ it.badge }}</span>
              </RouterLink>
            </div>
          </section>
        </nav>

        <nav class="tabstrip" aria-label="个人中心快捷导航">
          <RouterLink
            v-for="it in flatLinks"
            :key="it.label"
            :to="it.to"
            :class="{ on: isActive(it) }"
            :aria-current="isActive(it) ? 'page' : undefined"
          >
            <Icon :name="it.icon" :size="14" />
            <span>{{ it.label }}</span>
          </RouterLink>
        </nav>
      </aside>

      <main class="uc-main">
        <RouterView />
      </main>
    </div>

    <AppModal
      :open="avatarOpen"
      title="更换头像"
      description="支持 JPG / PNG，单张不超过 5 MiB。上传后立即生效。"
      size="sm"
      :close-on-overlay="!uploading"
      @close="closeAvatar"
    >
      <div class="avatar-form">
        <div class="preview">
          <img v-if="previewUrl" :src="previewUrl" alt="待上传头像预览" />
          <img v-else-if="user.profile?.avatarUrl" :src="user.profile.avatarUrl" alt="当前头像" />
          <span v-else>{{ firstChar }}</span>
        </div>
        <label class="pick">
          <Icon name="upload-simple" :size="15" />
          <span>{{ pickedFile ? '重新选择图片' : '选择图片' }}</span>
          <input type="file" accept="image/jpeg,image/png" :disabled="uploading" @change="pickFile" />
        </label>
        <p v-if="pickedFile" class="file-name">{{ pickedFile.name }}</p>
        <p v-if="uploadError" class="err" role="alert">{{ uploadError }}</p>
      </div>
      <template #footer>
        <button class="btn ghost sm" type="button" :disabled="uploading" @click="closeAvatar">取消</button>
        <button
          class="btn primary sm"
          type="button"
          :disabled="!pickedFile || uploading"
          @click="uploadAvatar"
        >
          {{ uploading ? '上传中…' : '上传头像' }}
        </button>
      </template>
    </AppModal>
  </div>
</template>

<style scoped lang="scss">
.uc {
  display: grid;
  gap: 16px;
  padding-top: 18px;
  padding-bottom: 40px;
}

.crumbs {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--ink-3);
  font-size: 12.5px;

  a:hover {
    color: var(--brand);
  }

  .cur {
    color: var(--ink-2);
  }

  :deep(svg) {
    width: 10px;
  }
}

.uc-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding: 18px 20px;

  .id {
    display: flex;
    align-items: center;
    gap: 14px;
  }

  .avatar {
    display: grid;
    place-items: center;
    width: 52px;
    height: 52px;
    border-radius: var(--radius-pill);
    background: var(--brand-tint);
    border: 1px solid var(--brand-line);
    color: var(--brand);
    font-size: 22px;
    font-weight: 700;
    flex: none;
    overflow: hidden;

    img {
      width: 100%;
      height: 100%;
      object-fit: cover;
    }
  }

  .nick {
    font-size: 18px;
    font-weight: 700;
    letter-spacing: -0.01em;
  }

  .id-meta {
    display: flex;
    align-items: center;
    gap: 12px;
    flex-wrap: wrap;
    margin-top: 6px;
    font-size: 12.5px;
    color: var(--ink-2);

    .chip {
      height: 22px;
    }

    .pts b {
      color: var(--brand);
      font-weight: 700;
      font-size: 14px;
    }

    .acct {
      color: var(--ink-3);
    }
  }

  .head-right {
    display: grid;
    justify-items: end;
    gap: 6px;

    .muted {
      color: var(--ink-3);
      font-size: 11.5px;
    }
  }
}

.uc-grid {
  display: grid;
  grid-template-columns: 232px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.uc-side {
  min-width: 0;
}

.side-groups {
  position: sticky;
  top: 62px;
  display: grid;
  gap: 6px;
  padding: 8px;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  background: var(--surface);

  h3 {
    padding: 8px 10px 4px;
    color: var(--ink-3);
    font-size: 11.5px;
    font-weight: 700;
    letter-spacing: 0.04em;
  }

  .nav-group + .nav-group h3 {
    border-top: 1px solid var(--line);
    padding-top: 12px;
  }
}

.group-rows {
  display: grid;
  gap: 1px;
}

.row {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 8px 10px 8px 8px;
  border: 0;
  border-left: 2px solid transparent;
  border-radius: 0 var(--radius-sm) var(--radius-sm) 0;
  background: none;
  color: var(--ink-2);
  font-size: 13.5px;
  text-align: left;
  cursor: pointer;

  .row-label {
    flex: none;
  }

  .row-badge {
    margin-left: auto;
    display: grid;
    place-items: center;
    min-width: 18px;
    height: 18px;
    padding: 0 5px;
    border-radius: var(--radius-pill);
    background: var(--trade);
    color: var(--on-strong);
    font-size: 11px;
    line-height: 18px;
  }

  :deep(svg) {
    flex: none;
    color: var(--ink-3);
  }

  &:hover {
    background: var(--surface-2);
    color: var(--brand);
  }

  &.on {
    background: var(--brand-tint);
    border-left-color: var(--brand);
    color: var(--brand);
    font-weight: 600;

    :deep(svg) {
      color: var(--brand);
    }
  }
}

.tabstrip {
  display: none;
}

.uc-main {
  min-width: 0;
}

/* ---------- 头像弹窗 ---------- */
.avatar-form {
  display: grid;
  justify-items: center;
  gap: 12px;
  padding: 6px 0;
}

.preview {
  display: grid;
  place-items: center;
  width: 116px;
  height: 116px;
  border-radius: var(--radius-pill);
  border: 1px dashed var(--line-2);
  background: var(--surface-2);
  color: var(--brand);
  font-size: 40px;
  font-weight: 700;
  overflow: hidden;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.pick {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 7px 16px;
  border: 1px solid var(--line-2);
  border-radius: var(--radius-pill);
  color: var(--ink-2);
  font-size: 13px;
  cursor: pointer;

  &:hover {
    border-color: var(--brand);
    color: var(--brand);
  }

  input {
    display: none;
  }
}

.file-name {
  color: var(--ink-3);
  font-size: 11.5px;
  word-break: break-all;
}

.err {
  color: var(--trade);
  font-size: 12.5px;
}

@media (max-width: 860px) {
  .uc-grid {
    grid-template-columns: 1fr;
  }

  .side-groups {
    display: none;
  }

  .tabstrip {
    display: flex;
    gap: 6px;
    overflow-x: auto;
    padding-bottom: 6px;
    scrollbar-width: thin;

    a {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      flex: none;
      padding: 7px 14px;
      border: 1px solid var(--line);
      border-radius: var(--radius-pill);
      background: var(--surface);
      color: var(--ink-2);
      font-size: 13px;
      white-space: nowrap;

      .num {
        color: var(--trade);
        font-size: 11.5px;
      }

      &.on {
        background: var(--brand);
        border-color: var(--brand);
        color: var(--on-brand);
        font-weight: 600;

        .num {
          color: var(--on-brand);
        }
      }
    }
  }
}
</style>
