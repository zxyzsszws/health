/**
 * 商城域接口（API接口文档.md §4.2–§4.6）。
 *
 * 与 `user-api.ts` 同构：只有薄薄的函数壳，`ApiResponse` 的解包、401 单飞续期、
 * 业务错误转 `ApiError` 全部由 `http.ts` 负责，这里不做任何 try/catch。
 *
 * 注意购物车与订单的写接口**都返回 `ApiResponse<Void>`**，调用方必须自己重新拉一次
 * `GET /shop/cart-item`（或订单列表）——服务端的金额是唯一权威（§8.2）。
 */
import { http } from './http';
import type { PageResult } from '@/types/api';
import type {
  CartVO,
  CategoryNodeVO,
  HomeConfigVO,
  OrderCardListVO,
  OrderCreateVO,
  OrderDetailVO,
  OrderPreviewVO,
  OrderStatusCountVO,
  OrderStatus,
  PaymentStatusVO,
  PrepayVO,
  ProductCardVO,
  ProductDetailVO,
  ShopVO,
} from '@/types/shop-api';

// ---------------------------------------------------------------- 商品 §4.2.1–§4.2.3

export interface ProductQuery {
  categoryId?: string;
  shopId?: string;
  keyword?: string;
  /** `composite | sales | priceAsc | priceDesc | newest`（后端白名单，传错会 400） */
  sortBy?: 'composite' | 'sales' | 'priceAsc' | 'priceDesc' | 'newest';
  page?: number;
  pageSize?: number;
}

/** 只带实际有值的参数，避免把 `undefined` 序列化成 `"undefined"` 传给后端。 */
function clean<T extends object>(params: T): Record<string, string | number> {
  const out: Record<string, string | number> = {};
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') out[k] = v as string | number;
  });
  return out;
}

export function listProducts(query: ProductQuery = {}): Promise<PageResult<ProductCardVO>> {
  return http.get<PageResult<ProductCardVO>>('/v1/shop/product', { params: clean(query) });
}

export function productDetail(id: string): Promise<ProductDetailVO> {
  return http.get<ProductDetailVO>(`/v1/shop/product/${id}`);
}

export function homeConfig(): Promise<HomeConfigVO> {
  return http.get<HomeConfigVO>('/v1/shop/product/home-config');
}

export function recommend(limit = 8): Promise<ProductCardVO[]> {
  return http.get<ProductCardVO[]>('/v1/shop/product/recommend', { params: { limit } });
}

/** v1.5 恒空数组（§7 #20），保留调用以便后端上线后自动生效。 */
export function constitutionKit(constitution?: string): Promise<ProductCardVO[]> {
  return http.get<ProductCardVO[]>('/v1/shop/product/constitution-kit', {
    params: clean({ constitution }),
  });
}

// ---------------------------------------------------------------- 分类 §4.2.4

export function categoryTree(): Promise<CategoryNodeVO[]> {
  return http.get<CategoryNodeVO[]>('/v1/shop/product-category/tree');
}

// ---------------------------------------------------------------- 店铺 §4.3

export function listShops(page = 1, pageSize = 20): Promise<PageResult<ShopVO>> {
  return http.get<PageResult<ShopVO>>('/v1/shop/shop', { params: { page, pageSize } });
}

export function shopDetail(id: string): Promise<ShopVO> {
  return http.get<ShopVO>(`/v1/shop/shop/${id}`);
}

export function shopProducts(
  id: string,
  query: Omit<ProductQuery, 'shopId' | 'categoryId'> = {}
): Promise<PageResult<ProductCardVO>> {
  return http.get<PageResult<ProductCardVO>>(`/v1/shop/shop/${id}/products`, {
    params: clean(query),
  });
}

// ---------------------------------------------------------------- 购物车 §4.4
//
// 7 个写接口全部返回 `ApiResponse<Void>`，改完必须重新 `cartView()`。

const CART = '/v1/shop/cart-item';

export function cartView(): Promise<CartVO> {
  return http.get<CartVO>(CART);
}

export function cartAdd(skuId: string, quantity = 1): Promise<void> {
  return http.post<void>(CART, { skuId, quantity });
}

export function cartSetQuantity(skuId: string, quantity: number): Promise<void> {
  return http.put<void>(`${CART}/${skuId}`, { quantity });
}

export function cartSetChecked(skuId: string, checked: boolean): Promise<void> {
  return http.put<void>(`${CART}/${skuId}/checked`, { checked });
}

export function cartCheckAll(checked: boolean): Promise<void> {
  return http.put<void>(`${CART}/check-all`, { checked });
}

export function cartRemove(skuId: string): Promise<void> {
  return http.delete<void>(`${CART}/${skuId}`);
}

export function cartBatchRemove(skuIds: string[]): Promise<void> {
  return http.post<void>(`${CART}/batch-remove`, { skuIds });
}

/** 登录后把游客购物车并入账号（未登录阶段的本地车为空，保留以备后用）。 */
export function cartMerge(items: { skuId: string; quantity: number }[]): Promise<void> {
  return http.post<void>(`${CART}/merge`, { items });
}

// ---------------------------------------------------------------- 订单 §4.5

const ORDER = '/v1/shop/order-main';

export interface OrderPreviewRequest {
  /** `cart` = 结算已勾选的行；`direct` = 直接买单个 SKU（后端 `SOURCE_DIRECT`，不是 `buyNow`） */
  source: 'cart' | 'direct';
  /** `source='direct'` 必填 */
  skuId?: string;
  quantity?: number;
  /** 套组场景，v1.5 未开通，传了也只按 `skuId` 走 */
  skuIds?: string[];
  addressId: string;
  deliveryType: 'express' | 'morning' | 'pickup';
  deliverySlot?: string;
  usedPoints?: number;
}

export interface OrderCreateRequest extends OrderPreviewRequest {
  /** 36 位 UUID，服务端 Redis SETNX 10 分钟做幂等（§1.11） */
  clientToken: string;
  /** 必须等于 preview 返回的 `payAmount`，不一致直接 2009 */
  expectedPayAmount: string;
  remark?: string;
  invoiceTitleType?: 'personal' | 'company';
  invoiceTitle?: string;
  invoiceTaxNo?: string;
}

export function orderPreview(payload: OrderPreviewRequest): Promise<OrderPreviewVO> {
  return http.post<OrderPreviewVO>(`${ORDER}/preview`, payload);
}

export function orderCreate(payload: OrderCreateRequest): Promise<OrderCreateVO> {
  return http.post<OrderCreateVO>(ORDER, payload);
}

export function orderList(
  status?: OrderStatus | 'all',
  page = 1,
  pageSize = 20
): Promise<PageResult<OrderCardListVO>> {
  return http.get<PageResult<OrderCardListVO>>(ORDER, {
    params: clean({ status: status && status !== 'all' ? status : undefined, page, pageSize }),
  });
}

export function orderStatusCount(): Promise<OrderStatusCountVO> {
  return http.get<OrderStatusCountVO>(`${ORDER}/status-count`);
}

export function orderDetail(id: string): Promise<OrderDetailVO> {
  return http.get<OrderDetailVO>(`${ORDER}/${id}`);
}

/** 后端字段是 `reasonCode`（≤32）/ `reasonText`（≤255），不是 `reason`。 */
export function orderCancel(
  id: string,
  reason?: { code?: string; text?: string }
): Promise<void> {
  const body = reason ? clean({ reasonCode: reason.code, reasonText: reason.text }) : undefined;
  return http.post<void>(`${ORDER}/${id}/cancel`, body);
}

export function orderConfirmReceipt(id: string): Promise<void> {
  return http.post<void>(`${ORDER}/${id}/confirm-receipt`);
}

export function orderRemindShip(id: string): Promise<void> {
  return http.post<void>(`${ORDER}/${id}/remind-ship`);
}

export function orderUpdateRemark(id: string, remark: string): Promise<void> {
  return http.put<void>(`${ORDER}/${id}/remark`, { remark });
}

// ---------------------------------------------------------------- 支付 §4.6

const PAY = '/v1/shop/payment';

export function prepay(
  orderId: string,
  payType: 'wechat' | 'alipay' | 'huabei' | 'balance' = 'wechat',
  installmentTerms = 0
): Promise<PrepayVO> {
  return http.post<PrepayVO>(`${PAY}/prepay`, { orderId, payType, installmentTerms });
}

export function paymentStatus(orderId: string): Promise<PaymentStatusVO> {
  return http.get<PaymentStatusVO>(`${PAY}/${orderId}`);
}

/** 仅演示环境：`HAIWU_MOCK_PAY_ENABLED=false` 时后端拒绝（8207）。 */
export function mockNotify(orderId: string): Promise<void> {
  return http.post<void>(`${PAY}/mock-notify`, { orderId });
}
