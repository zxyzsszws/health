/**
 * 用户域真实接口（API接口文档.md §4.1）；其他域在各自 API 模块中接入。
 */
import { http } from './http';
import type {
  AddressSaveRequest,
  AddressVO,
  MemberStats,
  PageResult,
  RegionVO,
  SysConfigPublic,
  UserSession,
  UserProfile,
  UserProfileUpdate,
} from '@/types/api';

// ---------------------------------------------------------------- 地址 §4.1.4

const ADDRESS = '/v1/user/address';

export function listAddresses(): Promise<AddressVO[]> {
  return http.get<AddressVO[]>(ADDRESS);
}

export function getAddress(id: string): Promise<AddressVO> {
  return http.get<AddressVO>(`${ADDRESS}/${id}`);
}

export function createAddress(payload: AddressSaveRequest): Promise<AddressVO> {
  return http.post<AddressVO>(ADDRESS, payload);
}

export function updateAddress(id: string, payload: AddressSaveRequest): Promise<AddressVO> {
  return http.put<AddressVO>(`${ADDRESS}/${id}`, payload);
}

export function deleteAddress(id: string): Promise<void> {
  return http.delete<void>(`${ADDRESS}/${id}`);
}

export function setDefaultAddress(id: string): Promise<AddressVO> {
  return http.put<AddressVO>(`${ADDRESS}/${id}/default`);
}

// ---------------------------------------------------------------- 地区 §3.2

/** `parentId` 省略返回省级（region_level = 1）。 */
export function listRegions(parentId?: string): Promise<RegionVO[]> {
  return http.get<RegionVO[]>('/v1/user/region/children', {
    params: parentId ? { parentId } : undefined,
  });
}

/** 自顶向下祖先链，编辑地址时回填级联选择器。 */
export function regionChain(id: string): Promise<RegionVO[]> {
  return http.get<RegionVO[]>(`/v1/user/region/${id}/chain`);
}

// ---------------------------------------------------------------- 用户 §4.1

export function memberStats(): Promise<MemberStats> {
  return http.get<MemberStats>('/v1/user/user/member-stats');
}

export function getProfile(): Promise<UserProfile> {
  return http.get<UserProfile>('/v1/user/user/me');
}

export function updateProfile(payload: UserProfileUpdate): Promise<void> {
  return http.put<void>('/v1/user/user/me', payload);
}

// ---------------------------------------------------------------- 系统配置

export function publicConfig(): Promise<SysConfigPublic> {
  return http.get<SysConfigPublic>('/v1/user/sys-config/public');
}

// ---------------------------------------------------------------- 会话 §2.6

export function listSessions(page = 1, pageSize = 20): Promise<PageResult<UserSession>> {
  return http.get<PageResult<UserSession>>('/v1/user/user-token', { params: { page, pageSize } });
}

export function revokeSession(id: string): Promise<void> {
  return http.delete<void>(`/v1/user/user-token/${id}`);
}
