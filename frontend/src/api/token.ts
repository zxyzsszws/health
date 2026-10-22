/**
 * 令牌存取与「会话已失效」事件。
 *
 * 单独成模块是为了让 `http.ts` 不依赖 Pinia store：拦截器在 store 初始化之前就可能触发
 * （例如首屏 `restore()` 打 `/auth/me`），互相 import 会成环。
 */
import type { LoginResult } from '@/types/api';

const ACCESS_KEY = 'haiwu.access-token';
const REFRESH_KEY = 'haiwu.refresh-token';

export function getAccessToken(): string | null {
  try {
    return localStorage.getItem(ACCESS_KEY);
  } catch {
    return null;
  }
}

export function getRefreshToken(): string | null {
  try {
    return localStorage.getItem(REFRESH_KEY);
  } catch {
    return null;
  }
}

export function setTokens(accessToken: string, refreshToken: string): void {
  try {
    localStorage.setItem(ACCESS_KEY, accessToken);
    localStorage.setItem(REFRESH_KEY, refreshToken);
  } catch {
    // 隐私模式禁用存储时降级为内存态：本次会话可用，刷新页面即登出
  }
}

export function clearTokens(): void {
  try {
    localStorage.removeItem(ACCESS_KEY);
    localStorage.removeItem(REFRESH_KEY);
  } catch {
    // ignore
  }
}

type SessionRefreshedHandler = (session: LoginResult) => void;
type SessionExpiredHandler = () => void;

/** store 与路由各注册一个，避免两边抢同一个回调。 */
const refreshedHandlers = new Set<SessionRefreshedHandler>();
const expiredHandlers = new Set<SessionExpiredHandler>();

/** 静默续期成功后回写 store（昵称、积分可能已变化）。返回注销函数。 */
export function onSessionRefreshed(handler: SessionRefreshedHandler): () => void {
  refreshedHandlers.add(handler);
  return () => refreshedHandlers.delete(handler);
}

/** 会话终结（1102/1103/1104/1105 或续期失败）时清路由并跳登录。返回注销函数。 */
export function onSessionExpired(handler: SessionExpiredHandler): () => void {
  expiredHandlers.add(handler);
  return () => expiredHandlers.delete(handler);
}

export function emitSessionRefreshed(session: LoginResult): void {
  for (const handler of refreshedHandlers) handler(session);
}

export function emitSessionExpired(): void {
  for (const handler of expiredHandlers) handler();
}
