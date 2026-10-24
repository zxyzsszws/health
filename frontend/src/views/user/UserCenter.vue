<script setup lang="ts">
import { computed, ref } from 'vue';
import { http, errorMessage } from '@/api/http';
import * as authApi from '@/api/auth';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@/components/Icon.vue';
import { useUserStore } from '@/stores/user';
import { useReveal } from '@/composables/useReveal';

useReveal();

const route = useRoute();
const router = useRouter();
const user = useUserStore();
const uploading = ref(false);
const uploadError = ref('');
async function uploadAvatar(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  uploadError.value = '';
  if (file.size > 5 * 1024 * 1024) { uploadError.value = '头像不能超过 5 MiB'; input.value = ''; return; }
  uploading.value = true;
  try {
    const form = new FormData();
    form.append('file', file);
    await http.post('/v1/user/media/avatar', form, { headers: { 'Content-Type': 'multipart/form-data' } });
    user.applyProfile(await authApi.me());
  } catch (error) { uploadError.value = errorMessage(error); }
  finally { uploading.value = false; input.value = ''; }
}

const firstChar = computed(() => (user.nickname || user.account || '海').charAt(0));
const childTitle = computed(() => (route.meta.title as string) || '账户总览');

type NavItem = {
  label: string;
  icon: string;
  to: string;
  badge?: number;
  exact?: boolean;
  noActive?: boolean;
  note?: string;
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
      { label: '优惠券', icon: 'ticket', to: '', note: '本期未开通' },
    ],
  },
  {
    title: '健康',
    items: [
      { label: '健康档案', icon: 'pulse', to: '/health' },
      { label: '体质自评', icon: 'scan', to: '/ai/tongue' },
      { label: '调理方案', icon: 'list-checks', to: '/health', noActive: true },
    ],
  },
  {
    title: '服务',
    items: [
      { label: '联系客服', icon: 'chat-circle', to: '', note: '本期未开通' },
      { label: '意见反馈', icon: 'chats-circle', to: '', note: '本期未开通' },
    ],
  },
];

const flatLinks = groups
  .flatMap((g) => g.items)
  .filter((it) => it.to && !it.noActive);

function isActive(item: NavItem): boolean {
  if (!item.to || item.noActive) return false;
  const p = route.path;
  if (item.exact) return p === item.to;
  return p === item.to || p.startsWith(`${item.to}/`);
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
        <span class="avatar" aria-hidden="true"><img v-if="user.profile?.avatarUrl" :src="user.profile.avatarUrl" alt="" style="width:100%;height:100%;object-fit:cover;border-radius:inherit" /><template v-else>{{ firstChar }}</template></span>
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
        <label v-if="user.hasPermission('user:profile:edit')" class="btn ghost sm">{{ uploading ? '正在上传…' : '更换头像' }}<input type="file" accept="image/jpeg,image/png" :disabled="uploading" style="display:none" @change="uploadAvatar" /></label>
        <p v-if="uploadError" role="alert">{{ uploadError }}</p>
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
              <template v-for="it in g.items" :key="it.label">
                <div v-if="!it.to" class="row off">
                  <Icon :name="it.icon" :size="15" />
                  <span class="row-label">{{ it.label }}</span>
                  <em v-if="it.note" class="row-note">{{ it.note }}</em>
                </div>
                <RouterLink
                  v-else
                  :to="it.to"
                  class="row"
                  :class="{ on: isActive(it) }"
                  :aria-current="isActive(it) ? 'page' : undefined"
                >
                  <Icon :name="it.icon" :size="15" />
                  <span class="row-label">{{ it.label }}</span>
                  <span v-if="it.badge" class="row-badge num">{{ it.badge }}</span>
                </RouterLink>
              </template>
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
            <span v-if="it.badge" class="num">{{ it.badge }}</span>
          </RouterLink>
        </nav>
      </aside>

      <main class="uc-main">
        <RouterView />
      </main>
    </div>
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

  &.off {
    color: var(--ink-3);
    cursor: not-allowed;

    .row-note {
      min-width: 0;
      margin-left: auto;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      font-style: normal;
      font-size: 11px;
      color: var(--ink-3);
    }
  }
}

.tabstrip {
  display: none;
}

.uc-main {
  min-width: 0;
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
