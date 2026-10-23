/**
 * 前端自有内容（不来自后端）。
 *
 * §7 #15 明确：Banner 位无 `BANNER` 表，运营图由前端持有；`quickEntries` 后端只下发入口 key
 * （`tongue / blood-pressure / tea / moxa`），文案与跳转路由也归前端；`constitutionKits` 在
 * v1.5 无套组表（§7 #12，`constitution-kit` 恒空数组），搭配规则与合计价暂由前端维护。
 *
 * 除了这三块，本文件**不再包含任何商品/店铺/分类/评价数据**——那些一律走
 * `src/api/shop-api.ts`（真实接口）与 `src/api/shop-assets.ts`（R12 本地素材映射）。
 */
import type { Banner } from '@/types/shop';
import { sceneImages } from '@/api/shop-assets';

export const banners: Banner[] = [
  {
    id: 'b1',
    title: '秋燥先养阴，一箱陈皮普洱',
    body: '新会 10 年陈皮配云南古树熟普，礼盒两份装。',
    action: '看礼盒',
    image: sceneImages.tcm,
    imageAlt: '中药材与青瓷茶器摆放在石板台面上',
  },
  {
    id: 'b2',
    title: '把血压计搬进手机里',
    body: '家庭监测设备直连健康档案，测量记录自动同步。',
    action: '逛智能监测',
    image: sceneImages.device,
    imageAlt: '血压计、体脂秤与健康手表摆放在浅灰台面上',
  },
  {
    id: 'b3',
    title: '舌象拍一张，调理方案跟着走',
    body: 'AI 舌诊给出体质倾向，商品按方案配好。',
    action: '拍舌象',
    image: sceneImages.tea,
    imageAlt: '玻璃壶将花草茶倒入白瓷杯中',
  },
];

export const promoTiles = sceneImages;

/** 快捷入口：`key` 与后端 `home-config.quickEntries` 的取值对齐（§4.2.2）。 */
export interface QuickEntry {
  key: string;
  label: string;
  icon: string;
  to: string;
  hint?: string;
}

export const quickEntries: QuickEntry[] = [
  { key: 'tongue', label: 'AI 舌诊', icon: 'scan', to: '/ai/tongue', hint: '3 秒出体质' },
  { key: 'constitution', label: '体质测评', icon: 'list-checks', to: '/health' },
  { key: 'profile', label: '健康档案', icon: 'file-text', to: '/health' },
  { key: 'coupon', label: '领券中心', icon: 'ticket', to: '/shop' },
  { key: 'community', label: '养生社区', icon: 'chats-circle', to: '/community' },
  { key: 'checkin', label: '每日签到', icon: 'calendar-check', to: '/shop' },
  { key: 'points', label: '积分商城', icon: 'coins', to: '/shop' },
  { key: 'appointment', label: '问诊预约', icon: 'user-focus', to: '/shop' },
];

/**
 * 体质套组（§7 #12 降级）。
 *
 * `products` 存的是**商品 `skuCode`**（seed 里每个商品的最低价格 SKU 编码与前端历史商品 id 同值），
 * 由 `useCards` 解析成真实卡片；`total` 是演示价，实际以下单预览为准。
 */
export const constitutionKits = [
  {
    id: 'k1',
    name: '气虚易疲',
    icon: 'battery-charging',
    line: '说话短、午后塌，重在补气健脾',
    items: '4 件搭配',
    total: 466,
    products: ['sku-chenpu', 'sku-goji', 'sku-reishi', 'sku-scale'],
  },
  {
    id: 'k2',
    name: '痰湿困重',
    icon: 'drop',
    line: '舌苔厚腻、体脂偏高，先祛湿',
    items: '3 件搭配',
    total: 397,
    products: ['sku-footbath', 'sku-scale', 'sku-goji'],
  },
  {
    id: 'k3',
    name: '阳虚畏寒',
    icon: 'snowflake',
    line: '手脚凉、夜尿多，艾灸加足浴',
    items: '3 件搭配',
    total: 517,
    products: ['sku-footbath', 'sku-chenpu', 'sku-bp'],
  },
  {
    id: 'k4',
    name: '血压波动',
    icon: 'heartbeat',
    line: '家庭监测为主，记录进档案',
    items: '2 件搭配',
    total: 498,
    products: ['sku-bp', 'sku-watch'],
  },
  {
    id: 'k5',
    name: '睡眠浅',
    icon: 'moon',
    line: '睡前一小时仪式，减少屏幕',
    items: '3 件搭配',
    total: 355,
    products: ['sku-footbath', 'sku-chenpu', 'sku-watch'],
  },
];
