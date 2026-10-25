/**
 * 前端唯一的 HTTP 出口（API接口文档.md §1.3 / §2.4 / §9 第 12 项）。
 *
 * 三条硬约束：
 * 1. **业务结果看 `body.code`，不看 HTTP 状态码**——下游服务业务失败也返回 HTTP 200。
 *    只有网关鉴权失败（缺头 / access 过期 / 令牌类型不符）是真实 401，且响应体同样是 `ApiResponse`。
 * 2. **401 必须单飞续期**——并发请求同时 401 时共用一个 in-flight refresh promise，
 *    否则轮换机制会把彼此的 refreshToken 互相作废。
 * 3. **不直连下游端口**——`baseURL` 固定 `/api`，由 Vite `server.proxy` 转到网关 8080。
 */
import axios, { AxiosError, type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios';
import type { ApiResponse, LoginResult } from '@/types/api';
import {
  clearTokens,
  emitSessionExpired,
  emitSessionRefreshed,
  getAccessToken,
  getRefreshToken,
  setTokens,
} from './token';

/** 服务端业务错误（含 HTTP 层失败）。`notEnabled` 覆盖 §7 的「本期未开通」降级码 82xx。 */
export class ApiError extends Error {
  readonly code: number;
  readonly traceId: string;
  readonly data: unknown;
  readonly httpStatus: number;

  constructor(code: number, message: string, traceId = '', data: unknown = null, httpStatus = 200) {
    super(message);
    this.name = 'ApiError';
    this.code = code;
    this.traceId = traceId;
    this.data = data;
    this.httpStatus = httpStatus;
  }

  /** 82xx：入口应置灰、不弹错误 toast（§1.3 / §7）。 */
  get notEnabled(): boolean {
    return this.code >= 8201 && this.code <= 8299;
  }

  /** 登录态类错误：已由拦截器统一跳登录，视图不再重复提示。 */
  get sessionInvalid(): boolean {
    return this.code === 401 || this.code === 1102 || this.code === 1103
      || this.code === 1104 || this.code === 1105;
  }

  /**
   * 限流（P5 起是真实 HTTP 429，body 里 code 也是 429）。
   *
   * <p>为什么单独一个判定而不是让视图比 `code === 429`：网关与 shop 的
   * Sentinel 分支都可能返回它，视图侧只需要「这是限流、可重试」这一个语义。
   * 不弹登录跳转、不当成业务失败，提示语里带上 traceId 便于对 Zipkin。
   */
  get rateLimited(): boolean {
    return this.code === 429 || this.httpStatus === 429;
  }

  /** 写操作要展示 traceId 才能排障（§1.2）。 */
  get detail(): string {
    return this.traceId ? `${this.message}（traceId ${this.traceId}）` : this.message;
  }
}

/** 后端 `ApiResponse` 的 HTTP 载体；`/api` 前缀由 Vite proxy 转到网关。 */
const instance = axios.create({
  baseURL: '/api',
  timeout: 12000,
  headers: { 'Content-Type': 'application/json' },
});

/** 续期请求本身不能再走拦截器，否则递归刷新。 */
const bare = axios.create({ baseURL: '/api', timeout: 12000 });

const AUTH_PATH = /^\/v1\/user\/auth\/(verification-code|login|refresh)$/;

function newTraceId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID().replace(/-/g, '');
  }
  return `${Date.now().toString(16)}${Math.random().toString(16).slice(2, 18)}`.padEnd(32, '0').slice(0, 32);
}

instance.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = getAccessToken();
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`);
  }
  if ((config.method ?? 'get').toUpperCase() !== 'GET') {
    // §1.2：写操作由前端生成 traceId，服务端未收到时自行生成
    config.headers.set('X-Trace-Id', newTraceId());
  }
  return config;
});

instance.interceptors.response.use(
  (response) => {
    const body = response.data as ApiResponse<unknown> | undefined;
    if (!body || typeof body.code !== 'number') {
      throw new ApiError(-1, '服务端返回格式异常', '', null, response.status);
    }
    if (body.code === 0) {
      // 直接交出 data，调用方拿到的是业务载荷而不是 AxiosResponse
      return body.data as unknown as typeof response;
    }
    throw new ApiError(body.code, body.message, body.traceId, body.data, response.status);
  },
  (error: AxiosError<ApiResponse<unknown>>) => {
    const body = error.response?.data;
    if (body && typeof body.code === 'number') {
      // 网关鉴权失败：HTTP 401 + 统一响应包（§1.3）
      // 1102 已禁用 / 1103 重放 / 1104 过期 / 1105 类型不符：本地令牌确定不可用，
      // 按 §2.7 清令牌并交由 onSessionExpired 跳登录（1102 的文案仍抛给调用方提示）
      if (body.code === 1102 || body.code === 1103 || body.code === 1104 || body.code === 1105) {
        expireSession();
      }
      return Promise.reject(new ApiError(body.code, body.message, body.traceId, body.data, error.response?.status ?? 200));
    }
    if (error.code === 'ECONNABORTED') {
      return Promise.reject(new ApiError(-2, '请求超时，请稍后重试', '', null, 0));
    }
    return Promise.reject(
      new ApiError(-3, '网络异常，请检查网关（127.0.0.1:8080）是否已启动', '', null, error.response?.status ?? 0)
    );
  }
);

// ---------------------------------------------------------------- 单飞续期

let refreshing: Promise<void> | null = null;

async function doRefresh(): Promise<void> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    expireSession();
    throw new ApiError(401, '登录已过期，请重新登录');
  }
  let body: ApiResponse<LoginResult>;
  try {
    const response = await bare.post<ApiResponse<LoginResult>>('/v1/user/auth/refresh', { refreshToken });
    body = response.data;
  } catch (error) {
    expireSession();
    throw new ApiError(401, '登录已过期，请重新登录');
  }
  if (body.code !== 0) {
    // 1103 重放 / 1104 过期 / 1105 类型不符：本地令牌已不可用
    expireSession();
    throw new ApiError(body.code, body.message, body.traceId);
  }
  setTokens(body.data.accessToken, body.data.refreshToken);
  emitSessionRefreshed(body.data);
}

/** 并发 401 只发一次续期请求（§2.4 强制要求）。 */
function refreshSession(): Promise<void> {
  if (!refreshing) {
    refreshing = doRefresh().finally(() => {
      refreshing = null;
    });
  }
  return refreshing;
}

function expireSession(): void {
  clearTokens();
  emitSessionExpired();
}

// ---------------------------------------------------------------- 请求入口

type RequestConfig = AxiosRequestConfig & { __retried?: boolean };

async function send<T>(config: RequestConfig): Promise<T> {
  // 响应拦截器已把 ApiResponse 拆成 data 返回，运行期是业务载荷，不是 AxiosResponse
  return (await instance.request(config)) as unknown as T;
}

async function request<T>(config: RequestConfig): Promise<T> {
  try {
    return await send<T>(config);
  } catch (error) {
    const authExpired = error instanceof ApiError && error.code === 401;
    const url = config.url ?? '';
    if (authExpired && !config.__retried && !AUTH_PATH.test(url)) {
      await refreshSession();
      return send<T>({ ...config, __retried: true });
    }
    throw error;
  }
}

export const http = {
  get<T>(url: string, config: AxiosRequestConfig = {}): Promise<T> {
    return request<T>({ ...config, method: 'get', url });
  },
  post<T>(url: string, data?: unknown, config: AxiosRequestConfig = {}): Promise<T> {
    return request<T>({ ...config, method: 'post', url, data });
  },
  put<T>(url: string, data?: unknown, config: AxiosRequestConfig = {}): Promise<T> {
    return request<T>({ ...config, method: 'put', url, data });
  },
  delete<T>(url: string, config: AxiosRequestConfig = {}): Promise<T> {
    return request<T>({ ...config, method: 'delete', url });
  },
};

/** 统一取可展示文案；82xx 与登录态错误不弹（由视图决定降级表现）。 */
export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return error.detail;
  }
  return error instanceof Error ? error.message : '请求失败';
}
