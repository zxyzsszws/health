/**
 * 与服务端 `ApiResponse` 对齐的传输层类型（API接口文档.md §1.2 / §1.4 / §1.8）。
 *
 * 序列化口径：所有主键与外键是 string（Java Long → 字符串），金额是 string（保留小数位），
 * 计数/阈值/成长值是 number，0/1 语义列是 boolean。
 */

export interface ApiResponse<T> {
  code: number;
  message: string;
  data: T;
  traceId: string;
}

export interface PageResult<T> {
  total: number;
  page: number;
  pageSize: number;
  records: T[];
}

/** `POST /auth/login`、`/auth/refresh` 的 `user` 与 `GET /auth/me` 同形（§2.6）。 */
export interface AuthUser {
  avatarFileId: string | null;
  avatarUrl: string | null;
  id: string;
  nickname: string;
  /** 脱敏展示位：138****6620 */
  phone: string;
  levelCode: string;
  levelName: string;
  points: number;
  growthValue: number;
  /** 本次为首登建号（登录响应才有值） */
  newAccount: boolean | null;
  /** 仅 /auth/me 返回 true */
  loggedIn: boolean | null;
  /** 启用角色编码，路由 meta.roles 与菜单过滤据此判定（§2.6） */
  roles: string[];
  /**
   * 角色展开后的权限编码，只读展示用（按钮/入口置灰）。
   * **不是安全边界**：真正的拦截在下游 `@RequiresPermission`，这里只是不渲染注定 403 的入口。
   */
  permissions: string[];
}

export interface LoginResult {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: AuthUser;
}

export interface CaptchaSend {
  expiresIn: number;
  intervalSeconds: number;
}

export interface AddressVO {
  id: string;
  receiver: string;
  /** 明文，编辑回填专用（§1.10） */
  phone: string;
  regionId: string;
  /** 空格分隔："浙江省 杭州市 西湖区" */
  regionFullName: string;
  detail: string;
  postcode: string | null;
  addressTag: string | null;
  isDefault: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface AddressSaveRequest {
  receiver: string;
  phone: string;
  regionId: string;
  detail: string;
  postcode?: string;
  addressTag?: string;
  isDefault?: boolean;
}

export interface RegionVO {
  id: string;
  parentId: string | null;
  name: string;
  shortName: string | null;
  fullName: string;
  code: string;
  /** 1 省 2 市 3 区县 4 街道 */
  regionLevel: number;
  sortOrder: number;
}

export interface LevelVO {
  code: string;
  name: string;
  /** 该级成长值门槛，BRONZE 为 0 */
  need: number;
  /** 距升到本级还差多少，仅 nextLevel 有值 */
  gap: number | null;
}

/**
 * 订单计数（API接口文档.md §5.4 #6 的 `OrderCountVO`，由 `member-stats` 透传）。
 *
 * 与 `OrderStatusCountVO`（§4.2.9，订单页 tab 角标）**字段名与集合都不同**：这里用 `total`、
 * 且不含 `closed`——个人中心只关心「有几单待办」。两者不要互相复用。
 */
export interface OrderCount {
  total: number;
  pendingPay: number;
  pendingShip: number;
  pendingRecv: number;
  completed: number;
}

export interface MemberStats {
  points: number;
  growthValue: number;
  currentLevel: LevelVO;
  /** GOLD 时为 null */
  nextLevel: LevelVO | null;
  levels: LevelVO[];
  /** v1.5 恒 0（8205 未开通） */
  checkinDays: number;
  /** shop 不可用时为 null（§7 降级），前端按 0 显示 */
  orderCount: OrderCount | null;
}

export interface UserSession {
  id: string;
  deviceInfo: string | null;
  ip: string | null;
  expiresAt: string;
  revokedAt: string | null;
  lastUsedAt: string | null;
  createdAt: string;
}

export interface UserProfile {
  id: string;
  username: string | null;
  nickname: string;
  phone: string;
  email: string | null;
  gender: number;
  birthDate: string | null;
  avatarFileId: string;
  avatarUrl: string | null;
  points: number;
  growthValue: number;
  levelCode: string;
  levelName: string;
  registerSource: string;
  status: number;
  lastLoginAt: string | null;
  createdAt: string;
}

export interface UserProfileUpdate {
  nickname?: string;
  gender?: number;
  birthDate?: string;
  email?: string;
}

/** `GET /sys-config/public`：金额类是 string（§1.4），阈值类是 number。 */
export interface SysConfigPublic {
  freeShippingThreshold: string;
  baseFreightAmount: string;
  deliveryMorningExtraFee: string;
  lowStockThreshold: number;
  cartMaxLines: number;
  orderHoldMinutes: number;
  pointsDeductMinPoints: number;
  pointsDeductMaxAmount: string;
  pointsPerYuan: number;
  levelSilverGrowth: number;
  levelGoldGrowth: number;
  communityBannedClaimsEnabled: boolean;
  communityMediaMax: number;
  communityTagMax: number;
  addressMaxCount: number;
  homeConfig: unknown;
  constitutionQuestionnaire: unknown;
}
