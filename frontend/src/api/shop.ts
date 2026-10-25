/** 前端静态 Banner 与入口文案；业务商品/店铺/套组数据均来自 shop-api。 */
import type { Banner } from '@/types/shop';
import { sceneImages } from '@/api/shop-assets';

export const banners: Banner[] = [
  { id: 'b1', title: '日常食养，按需选购', body: '查看在售商品、规格与价格，以结算预览为准。', action: '浏览商品', image: sceneImages.tcm, imageAlt: '中药材与青瓷茶器摆放在石板台面上' },
  { id: 'b2', title: '把每日读数记进健康档案', body: '支持手工记录体征并查看趋势，设备自动同步尚未开放。', action: '逛智能监测', image: sceneImages.device, imageAlt: '血压计、体脂秤与健康手表摆放在浅灰台面上' },
  { id: 'b3', title: '完成问卷，了解体质倾向', body: '九维问卷自评与调理建议，不进行舌象图像识别。', action: '开始体质自评', image: sceneImages.tea, imageAlt: '玻璃壶将花草茶倒入白瓷杯中' },
];
export const promoTiles = sceneImages;
export interface QuickEntry { key: string; label: string; icon: string; to: string; hint?: string }
/** home-config 下发 key 后只渲染此处已支持的入口，未知 key 不伪造跳转。 */
export const quickEntries: QuickEntry[] = [
  { key: 'tongue', label: '体质自评', icon: 'scan', to: '/health/assessment', hint: '九维问卷' },
  { key: 'blood-pressure', label: '体征记录', icon: 'pulse', to: '/health/vitals', hint: '手工录入' },
  { key: 'tea', label: '养生茶饮', icon: 'leaf', to: '/shop/list?cat=1' },
  { key: 'moxa', label: '艾灸理疗', icon: 'first-aid', to: '/shop/list?cat=3' },
  { key: 'profile', label: '健康档案', icon: 'file-text', to: '/health/profile' },
  { key: 'community', label: '养生社区', icon: 'chats-circle', to: '/community' },
];
