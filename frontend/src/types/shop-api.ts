/**
 * 商城域的真实响应类型（API接口文档.md §4.2 / §4.3 / §4.4 / §4.5）。
 *
 * 三条口径与 §1.4 序列化一致，视图里不要再做二次推断：
 * - 所有 **id 与金额都是字符串**（`Long` 走 §1.4 的 Long→string，`BigDecimal` 走 toPlainString）。
 * - `Integer`（库存、销量、时长）仍是数字，`rating`/`positiveRate` 是字符串。
 * - 时间统一 `"yyyy-MM-dd HH:mm:ss"`，直接可比较、可直接展示。
 *
 * R12：v1.5 无文件服务，`mainImageFileId`/`coverFileId`/`gallery[].fileId` 一律 `"0"`，
 * 前端按 `skuCode` 走本地素材映射（见 `src/api/shop-assets.ts`）。
 */

/** §4.2.1 商品卡片，列表 / 推荐 / 店内商品 / 详情页共用。 */
export interface ProductCardVO {
  id: string;
  /** 最低价在售 SKU 主键：列表页「加入购物车」直接用它 */
  skuId: string | null;
  /** 最低价 SKU 编码，R12 本地素材映射键 */
  skuCode: string | null;
  name: string;
  subtitle: string;
  categoryName: string;
  brandName: string;
  shopId: string;
  price: string;
  listPrice: string | null;
  stock: number;
  soldCount: number;
  rating: string;
  positiveRate: string;
  reviewCount: number;
  tagNames: string[];
  mainImageFileId: string;
  mainImageUrl: string | null;
  imageAlt: string;
  freeShipping: boolean;
  shipHours: number;
}

/** §4.2.3 图集项。`fileId` 恒 `"0"`，按顺序映射到本地场景图。 */
export interface GalleryImageVO {
  fileId: string;
  url: string | null;
  alt: string;
  imageType: 'main' | 'scene';
  width: number | null;
  height: number | null;
  sortOrder: number;
}

export interface SkuGroupValueVO {
  name: string;
  priceDelta: string;
  stock: number | null;
}

export interface SkuGroupVO {
  name: string;
  hint: string | null;
  values: SkuGroupValueVO[];
}

/** §4.2.3 完整 SKU 行。`specPath` 形如 `["规格:250g 罐装"]`。 */
export interface ProductSkuVO {
  id: string;
  skuCode: string;
  skuName: string;
  specText: string;
  specPath: string[];
  price: string;
  marketPrice: string | null;
  stock: number;
  sales: number;
  weightGram: number | null;
  status: string;
}

export interface LabelValueVO {
  label: string;
  value: string;
}

export interface ServicePromiseVO {
  icon: string;
  title: string;
  line: string;
}

export interface HighlightVO {
  title: string;
  body: string;
}

export interface DetailBlockVO {
  title: string;
  paras: string[];
}

export interface ShopBriefVO {
  id: string;
  displayName: string;
  shopType: string;
  positiveRate: string;
  shipHours: number;
  followerCount: number;
}

export interface ReviewTagVO {
  name: string;
  count: number;
  sentiment: 'positive' | 'neutral' | 'negative';
}

export interface ConstitutionMatchVO {
  constitution: string;
  line: string;
  score: number;
}

export interface ProductDetailVO extends ProductCardVO {
  description: string;
  gallery: GalleryImageVO[];
  skuGroups: SkuGroupVO[];
  skus: ProductSkuVO[];
  attributes: LabelValueVO[];
  services: ServicePromiseVO[];
  highlights: HighlightVO[];
  /** §8.2：mock 的 `sections` 改名为 `detailBlocks`，正文在 `paras[]` */
  detailBlocks: DetailBlockVO[];
  shop: ShopBriefVO | null;
  reviewTags: ReviewTagVO[];
  matching: ConstitutionMatchVO[];
  lowStockThreshold: number;
}

/** §4.2.4 分类树。`icon` 只有一级有，二级为 null。 */
export interface CategoryNodeVO {
  id: string;
  name: string;
  icon: string | null;
  level: number;
  isHot: boolean;
  sortOrder: number;
  productCount: number;
  children: CategoryNodeVO[] | null;
}

export interface HomeFloorVO {
  title: string;
  categoryIds: string[];
}

/** §4.2.2 首页运营位。`quickEntries` 是入口 key，不是文案。 */
export interface HomeConfigVO {
  quickEntries: string[];
  floors: HomeFloorVO[];
}

/** §4.3 店铺。 */
export interface ShopVO {
  id: string;
  shopNo: string;
  shopName: string;
  displayName: string;
  brandName: string;
  shopType: string;
  tagline: string;
  place: string;
  sinceYear: number;
  followerCount: number;
  positiveRate: string;
  shipHours: number;
  mainImageFileId: string | null;
  qualifications: LabelValueVO[];
  notices: string[];
  status: string;
}

// ---------------------------------------------------------------- 购物车 §4.4

export interface CartLineVO {
  skuId: string;
  productId: string;
  skuCode: string;
  name: string;
  specText: string;
  price: string;
  /** 相对最低价 SKU 的加价（选中的规格比最低价贵多少） */
  addedPrice: string;
  /** 加购后降价了多少，>0 时展示「降价」标记 */
  priceDropAmount: string;
  quantity: number;
  stock: number;
  checked: boolean;
  productStatus: string;
  skuStatus: string;
  mainImageFileId: string;
  imageAlt: string;
  freeShipping: boolean;
}

export interface CartGroupVO {
  shopId: string;
  shopName: string;
  shopType: string;
  lines: CartLineVO[];
}

/**
 * 购物车金额**唯一权威**（§8.2：删除前端的本地运费/应付估算）。
 * `payAmount = goodsAmount − discountAmount − pointDeductAmount + freightAmount`。
 */
export interface CartSummaryVO {
  count: number;
  selectedCount: number;
  goodsAmount: string;
  discountAmount: string;
  pointDeductAmount: string;
  freightAmount: string;
  payAmount: string;
  freeShipping: boolean;
  thresholdGap: string;
  cartMaxLines: number;
  lowStockThreshold: number;
  /** v1.5 恒空数组（§7 #1，8203） */
  applicableCoupons: unknown[];
}

export interface CartVO {
  groups: CartGroupVO[];
  summary: CartSummaryVO;
}

// ---------------------------------------------------------------- 订单 §4.5

export interface AddressPreviewVO {
  id: string;
  receiver: string;
  phone: string;
  regionFullName: string;
  detail: string;
  addressTag: string | null;
}

export interface PreviewItemVO {
  skuId: string;
  productId: string;
  name: string;
  specText: string;
  price: string;
  quantity: number;
  subtotal: string;
}

export interface PointDeductVO {
  availablePoints: number;
  minPoints: number;
  maxAmount: string;
  usedPoints: number;
  deductAmount: string;
  suggestedPoints: number;
}

export interface DeliveryOptionVO {
  type: 'express' | 'morning' | 'pickup';
  label: string;
  extraFee: string;
  note: string;
}

export interface PriceChangedVO {
  skuId: string;
  previousPrice: string;
  currentPrice: string;
}

export interface InvalidItemVO {
  skuId: string;
  reason: string;
}

/** §4.5.1 订单预览，金额与积分的**唯一定义方**。 */
export interface OrderPreviewVO {
  address: AddressPreviewVO | null;
  items: PreviewItemVO[];
  goodsAmount: string;
  discountAmount: string;
  pointDeduct: PointDeductVO;
  freightAmount: string;
  payAmount: string;
  freeShipping: boolean;
  thresholdGap: string;
  deliveryOptions: DeliveryOptionVO[];
  /** 可选配送时段，服务端白名单下发（下单时 `deliverySlot` 按同一份校验） */
  deliverySlots: string[];
  /** v1.5 恒空数组（8203） */
  coupons: unknown[];
  invoiceEnabled: boolean;
  payDeadlineMinutes: number;
  priceChanged: PriceChangedVO[];
  invalid: InvalidItemVO[];
}

export interface OrderCreateVO {
  id: string;
  orderNo: string;
  status: OrderStatus;
  payAmount: string;
  payDeadlineAt: string;
  payNo: string | null;
}

export type OrderStatus =
  | 'pending_pay'
  | 'pending_ship'
  | 'pending_recv'
  | 'completed'
  | 'closed';

export interface OrderActionsVO {
  canPay: boolean;
  canCancel: boolean;
  canConfirm: boolean;
  canRemindShip: boolean;
  canRefund: boolean;
}

export interface OrderCardVO {
  id: string;
  orderNo: string;
  status: OrderStatus;
  shopId: string;
  shopName: string;
  itemKinds: number;
  totalQuantity: number;
  goodsAmount: string;
  discountAmount: string;
  pointDeductAmount: string;
  freightAmount: string;
  payAmount: string;
  createdAt: string;
  payDeadlineAt: string | null;
  actions: OrderActionsVO;
}

export interface OrderCardItemVO {
  skuId: string;
  name: string;
  specText: string;
  unitPrice: string;
  quantity: number;
  coverFileId: string;
  imageAlt: string;
}

export interface OrderCardListVO extends OrderCardVO {
  items: OrderCardItemVO[];
}

export interface OrderDetailItemVO {
  productId: string;
  skuId: string;
  skuCode: string;
  name: string;
  specText: string;
  categoryId: string | null;
  price: string;
  unitPrice: string;
  quantity: number;
  subtotal: string;
  discountAmount: string;
  payAmount: string;
  refundedAmount: string;
  coverFileId: string;
  imageAlt: string;
}

export interface TimelineNodeVO {
  nodeCode: string;
  nodeLabel: string;
  happenedAt: string | null;
  isDone: boolean;
  operatorType: string;
  sortOrder: number;
  remark: string | null;
}

export interface ExpressTrackVO {
  time: string;
  label: string;
  city: string;
}

export interface ExpressVO {
  company: string;
  no: string;
  state: string;
  eta: string;
  tracks: ExpressTrackVO[];
}

export interface PaymentInfoVO {
  payNo: string;
  payType: string;
  installmentTerms: number;
  status: string;
  amount: string;
  paidAmount: string;
  refundAmount: string;
  channelTradeNo: string | null;
  paidAt: string | null;
}

export interface InvoiceVO {
  titleType: 'personal' | 'company';
  title: string;
  taxNo: string | null;
}

export interface OrderDetailVO extends OrderCardVO {
  receiver: { name: string; phone: string; regionText: string; detail: string } | null;
  items: OrderDetailItemVO[];
  timeline: TimelineNodeVO[];
  express: ExpressVO | null;
  payment: PaymentInfoVO | null;
  invoice: InvoiceVO | null;
  cancelType: string | null;
  cancelReason: string | null;
  deliveryType: string | null;
  deliverySlot: string | null;
  remark: string | null;
  usedPoints: number;
  parentOrderNo: string | null;
  paidAt: string | null;
  shippedAt: string | null;
  receivedAt: string | null;
  completedAt: string | null;
  closedAt: string | null;
}

export interface OrderStatusCountVO {
  all: number;
  pendingPay: number;
  pendingShip: number;
  pendingRecv: number;
  completed: number;
  closed: number;
}

// ---------------------------------------------------------------- 支付 §4.6

export interface PrepayVO {
  payNo: string;
  orderId: string;
  amount: string;
  payType: string;
  status: string;
  expireAt: string;
  channel: { mock: boolean; hint: string } | null;
}

export interface PaymentStatusVO {
  payNo: string;
  status: string;
  paidAt: string | null;
  paidAmount: string;
  orderStatus: OrderStatus;
}
