import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import type { AuthUser, LoginResult } from '@/types/api';
import * as authApi from '@/api/auth';
import {
  clearTokens,
  getAccessToken,
  getRefreshToken,
  onSessionExpired,
  onSessionRefreshed,
  setTokens,
} from '@/api/token';

type Theme = 'light' | 'dark';

/**
 * 登录态来自真实接口（API接口文档.md §8.2 最后一行：不再硬编码 `loggedIn = true`）。
 *
 * 状态判定：本地有 accessToken 只是「可能已登录」，真实身份由 `GET /auth/me` 确认。
 * `hydrate()` 在路由守卫里首次 await，避免刷新页面后短暂闪现未登录态。
 */
export const useUserStore = defineStore('user', () => {
  const theme = ref<Theme>(
    (document.documentElement.getAttribute('data-theme') as Theme) || 'light'
  );

  const profile = ref<AuthUser | null>(null);
  const loading = ref(false);
  /** 首次 hydrate 是否已结束（成功或失败），路由守卫据此决定要不要等待 */
  const hydrated = ref(false);

  const loggedIn = computed(() => profile.value !== null);
  const nickname = computed(() => profile.value?.nickname ?? '');
  const level = computed(() => profile.value?.levelName ?? '');
  const levelCode = computed(() => profile.value?.levelCode ?? '');
  const points = computed(() => profile.value?.points ?? 0);
  const growthValue = computed(() => profile.value?.growthValue ?? 0);
  const account = computed(() => profile.value?.phone ?? '');
  const userId = computed(() => profile.value?.id ?? '');

  function toggleTheme() {
    theme.value = theme.value === 'dark' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', theme.value);
    localStorage.setItem('haiwu-theme', theme.value);
  }

  function apply(session: LoginResult) {
    setTokens(session.accessToken, session.refreshToken);
    profile.value = session.user;
    hydrated.value = true;
  }

  function applyProfile(next: AuthUser) {
    profile.value = next;
    hydrated.value = true;
  }

  function reset() {
    clearTokens();
    profile.value = null;
    hydrated.value = true;
  }

  /** 有本地令牌就向服务端确认身份；没有令牌直接判定未登录。 */
  async function hydrate(): Promise<void> {
    if (hydrated.value || loading.value) return;
    if (!getAccessToken() && !getRefreshToken()) {
      hydrated.value = true;
      return;
    }
    loading.value = true;
    try {
      applyProfile(await authApi.me());
    } catch {
      // 令牌不可用（含续期失败）；拦截器已清本地令牌
      profile.value = null;
      hydrated.value = true;
    } finally {
      loading.value = false;
    }
  }

  /** 路由守卫用：只等第一次。 */
  async function ensureHydrated(): Promise<void> {
    if (!hydrated.value) await hydrate();
  }

  async function login(phone: string, code: string): Promise<LoginResult> {
    const session = await authApi.login(phone, code, authApi.deviceInfo());
    apply(session);
    return session;
  }

  async function logout(): Promise<void> {
    const refreshToken = getRefreshToken();
    if (refreshToken) {
      try {
        // 服务端静默成功；网络失败也要清本地，否则用户永远退不出去
        await authApi.logout(refreshToken);
      } catch {
        // ignore
      }
    }
    reset();
  }

  /** 静默续期后由拦截器回写：积分/昵称可能已变化。 */
  function onRefreshed(session: LoginResult) {
    profile.value = session.user;
  }

  function onExpired() {
    profile.value = null;
    hydrated.value = true;
  }

  onSessionRefreshed(onRefreshed);
  onSessionExpired(onExpired);

  return {
    theme,
    profile,
    loading,
    hydrated,
    loggedIn,
    nickname,
    level,
    levelCode,
    points,
    growthValue,
    account,
    userId,
    toggleTheme,
    hydrate,
    ensureHydrated,
    login,
    logout,
    applyProfile,
    reset,
  };
});
