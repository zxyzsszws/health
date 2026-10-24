/**
 * R12 本地素材映射 —— 后端不返回任何图片 URL（§7 #16），`mainImageFileId` 恒 `"0"`。
 *
 * 映射键是 **`skuCode`**（商品卡片上给的是「最低价 SKU 的编码」），详情页 / 购物车行 /
 * 订单行各自带 `skuCode` 或 `coverFileId`+`imageAlt`，都从这里取图。
 *
 * 兜底顺序：`skuCode` → `imageAlt` 文本 → 通用占位图。**不要再按商品名做字符串匹配**——
 * §8.2 明确删掉了 `shopForProduct` 那套 brand 名匹配，跨表关系一律走后端下发的 id。
 */
import teaGift from '@/assets/images/p-chenpu-tea-giftbox.jpg';
import goji from '@/assets/images/p-goji-jar.jpg';
import footBath from '@/assets/images/p-mugwort-foot-bath.jpg';
import reishi from '@/assets/images/p-reishi-spore-powder.jpg';
import bpMonitor from '@/assets/images/p-blood-pressure-monitor.jpg';
import scale from '@/assets/images/p-body-fat-scale.jpg';
import watch from '@/assets/images/p-health-watch.jpg';
import bannerTcm from '@/assets/images/banner-tcm-wellness.jpg';
import bannerDevice from '@/assets/images/banner-smart-devices.jpg';
import bannerTea from '@/assets/images/banner-herbal-tea.jpg';

export const sceneImages = {
  tcm: bannerTcm,
  device: bannerDevice,
  tea: bannerTea,
} as const;

/**
 * `skuCode` → 本地图片。每个商品的**最低价 SKU** 编码必须出现在这里
 * （seed/01_shop_products.sql 文件末尾有同一份清单的自检注释）。
 */
const IMAGE_BY_SKU: Record<string, string> = {
  'sku-chenpu': teaGift,
  'sku-chenpu-gift': teaGift,
  'sku-chenpu-sample': teaGift,
  'sku-goji': goji,
  'sku-goji-family': goji,
  'sku-footbath': footBath,
  'sku-footbath-60': footBath,
  'sku-reishi': reishi,
  'sku-reishi-90': reishi,
  'sku-bp': bpMonitor,
  'sku-bp-pro': bpMonitor,
  'sku-oximeter': bpMonitor,
  'sku-scale': scale,
  'sku-watch': watch,
  'sku-watch-pro': watch,
  'sku-watch-elder': watch,
  'sku-meigui': bannerTea,
  'sku-suanzaoren': footBath,
  'sku-suanzaoren-60': footBath,
  'sku-huangqi': bannerTcm,
  'sku-huangqi-500': bannerTcm,
};

/**
 * `imageAlt` 文本 → 本地图片。图集项 / 订单行没有 `skuCode` 时按 alt 反查，
 * 这份表与 seed 里的 `image_alt` 逐字对应。
 */
const IMAGE_BY_ALT: Record<string, string> = {
  '深绿色礼盒内两块茶饼与一碟陈皮': teaGift,
  '玻璃罐装的干枸杞，深绿罐盖': goji,
  '亚麻滤袋与木盘上的干艾草': footBath,
  '亚麻滤袋与木盘上的干草本': footBath,
  '深灰罐装孢子粉与两朵灵芝': reishi,
  '白色上臂式血压计与灰色袖带': bpMonitor,
  '钢化玻璃面板的智能体脂秤': scale,
  '石墨色表壳配玉绿表带的健康手表': watch,
  '玻璃壶将花草茶倒入白瓷杯中': bannerTea,
  '中药材与青瓷茶器摆放在石板台面上': bannerTcm,
  '血压计、体脂秤与健康手表摆放在浅灰台面上': bannerDevice,
};

const FALLBACK = bannerTcm;

/** 按 `skuCode` 取图；未知编码回落到 `imageAlt` 反查，再回落到通用图。 */
export function imageFor(skuCode: string | null | undefined, imageAlt?: string | null, fileId?: string | null): string {
  if (fileId && fileId !== '0') return `/api/v1/shop/media/${fileId}`;
  if (skuCode && IMAGE_BY_SKU[skuCode]) return IMAGE_BY_SKU[skuCode];
  if (imageAlt && IMAGE_BY_ALT[imageAlt]) return IMAGE_BY_ALT[imageAlt];
  return FALLBACK;
}

/**
 * 只按 `imageAlt` 反查，查不到返回 `null`。
 *
 * 图集里的 `scene` 项必须用它——`imageFor` 会先命中 `skuCode`，导致三张图全变成主图。
 */
export function imageByAlt(imageAlt: string | null | undefined): string | null {
  if (!imageAlt) return null;
  return IMAGE_BY_ALT[imageAlt] ?? null;
}

/** 图集场景图：按 `sortOrder` 取 `scene` 类型的三张，按序轮转。 */
export function sceneFor(index: number): string {
  const scenes = [sceneImages.tcm, sceneImages.tea, sceneImages.device];
  return scenes[index % scenes.length];
}
