/**
 * 鉴权与会话（API接口文档.md §2.6）。
 *
 * 验证码**不经接口下发**（§1.10）：后端只把 `[DEV-CODE]` 打进日志，
 * 联调时从 `haiwu-user` 的控制台 / 日志文件里读。
 */
import { http } from './http';
import type { AuthUser, CaptchaSend, LoginResult } from '@/types/api';

const BASE = '/v1/user/auth';

/** `scene` v1.5 只开放 `login`（首登即注册，其余四值 1005）。 */
export function sendVerificationCode(target: string, scene = 'login'): Promise<CaptchaSend> {
  return http.post<CaptchaSend>(`${BASE}/verification-code`, { target, scene });
}

export function login(phone: string, code: string, deviceInfo?: string): Promise<LoginResult> {
  return http.post<LoginResult>(`${BASE}/login`, { phone, code, deviceInfo });
}

export function refresh(refreshToken: string): Promise<LoginResult> {
  return http.post<LoginResult>(`${BASE}/refresh`, { refreshToken });
}

/** 退出：吊销当前会话，静默成功（不是自己的 / 已吊销也返回成功）。 */
export function logout(refreshToken: string): Promise<void> {
  return http.post<void>(`${BASE}/logout`, { refreshToken });
}

/** 当前用户概要；access 过期时由拦截器静默续期后重放。 */
export function me(): Promise<AuthUser> {
  return http.get<AuthUser>(`${BASE}/me`);
}

/** 取 UA 摘要落 `USER_TOKEN.device_info`（服务端 varchar(255) 截断）。 */
export function deviceInfo(): string {
  return navigator.userAgent.slice(0, 200);
}
