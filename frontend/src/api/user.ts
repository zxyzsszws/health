import type { Address, Coupon, Order, OrderItem } from '@/types/user';
import { findListing, findShop } from './shop';

function item(id: string, specs: string, qty: number, priceDelta = 0): OrderItem {
  const p = findListing(id);
  if (!p) throw new Error(`unknown product ${id}`);
  return {
    id: p.id,
    name: p.name,
    image: p.image,
    imageAlt: p.imageAlt,
    specs,
    price: p.price + priceDelta,
    qty,
  };
}

function sum(list: OrderItem[]): number {
  return Math.round(list.reduce((s, i) => s + i.price * i.qty, 0) * 100) / 100;
}

export { sum as orderItemsTotal };

export const orders: Order[] = [
  {
    id: 'HW202610080912',
    createdAt: '2026-10-08 09:12',
    status: 'pending_pay',
    shopId: 'sh-haiwu',
    shopName: findShop('sh-haiwu')!.display,
    items: [item('sku-chenpu', '礼盒 250g × 2 · 足火', 1), item('sku-goji', '268g 单罐 · 头茬大果', 2)],
    goodsTotal: 427.8,
    discount: 30,
    freight: 0,
    payTotal: 397.8,
    payMethod: '未支付',
    addressSummary: '沈茉 138****6620 · 浙江省杭州市西湖区文三路 168 号 5 幢 1203',
    remark: '工作日送达即可',
    timeline: [
      { label: '提交订单', time: '10-08 09:12', done: true },
      { label: '等待付款', time: '10-08 09:12', done: false },
      { label: '仓库出库', time: '预计 10-09', done: false },
      { label: '配送完成', time: '预计 10-11', done: false },
    ],
  },
  {
    id: 'HW202610061748',
    createdAt: '2026-10-06 17:48',
    status: 'pending_ship',
    shopId: 'sh-weiheng',
    shopName: findShop('sh-weiheng')!.display,
    items: [item('sku-bp', '标准版 · 单机', 1)],
    goodsTotal: 299,
    discount: 0,
    freight: 0,
    payTotal: 299,
    payMethod: '花呗 3 期',
    addressSummary: '沈茉 138****6620 · 浙江省杭州市西湖区文三路 168 号 5 幢 1203',
    invoice: '电子普通发票 · 个人',
    timeline: [
      { label: '提交订单', time: '10-06 17:48', done: true },
      { label: '支付成功', time: '10-06 17:49', done: true },
      { label: '商家备货', time: '10-07 08:20', done: true },
      { label: '仓库出库', time: '预计 10-09 18:00', done: false },
      { label: '配送完成', time: '待定', done: false },
    ],
  },
  {
    id: 'HW202610031104',
    createdAt: '2026-10-03 11:04',
    status: 'pending_recv',
    shopId: 'sh-jiuitang',
    shopName: findShop('sh-jiuitang')!.display,
    items: [item('sku-footbath', '30 袋 · 艾草生姜', 2), item('sku-suanzaoren', '30 袋', 1)],
    goodsTotal: 364,
    discount: 20,
    freight: 0,
    payTotal: 344,
    payMethod: '微信支付',
    addressSummary: '沈文康 137****0841 · 浙江省杭州市拱墅区大关南三苑 3 幢 2 单元 501',
    express: {
      company: '顺丰速运',
      no: 'SF 3 0 1 7 8 8 2 6 4 1',
      state: '派送中',
      eta: '今日 18:00 前',
      tracks: [
        { time: '10-05 07:41', label: '杭州拱墅转运中心 已发出' },
        { time: '10-05 12:03', label: '杭州大关营业点 已收入' },
        { time: '10-05 15:26', label: '派件中，快递员 王师傅 187****4402' },
      ],
    },
    timeline: [
      { label: '提交订单', time: '10-03 11:04', done: true },
      { label: '支付成功', time: '10-03 11:05', done: true },
      { label: '仓库出库', time: '10-04 09:12', done: true },
      { label: '运输中', time: '10-05 15:26', done: true },
      { label: '配送完成', time: '预计今日', done: false },
    ],
  },
  {
    id: 'HW202609211530',
    createdAt: '2026-09-21 15:30',
    status: 'completed',
    shopId: 'sh-zhiwei',
    shopName: findShop('sh-zhiwei')!.display,
    items: [item('sku-watch-elder', '长辈版 · 加收纳盒与电源', 1, 78)],
    goodsTotal: 827,
    discount: 78,
    freight: 0,
    payTotal: 749,
    payMethod: '微信支付',
    addressSummary: '沈文康 137****0841 · 浙江省杭州市拱墅区大关南三苑 3 幢 2 单元 501',
    invoice: '电子普通发票 · 个人',
    timeline: [
      { label: '提交订单', time: '09-21 15:30', done: true },
      { label: '支付成功', time: '09-21 15:31', done: true },
      { label: '仓库出库', time: '09-22 10:02', done: true },
      { label: '配送完成', time: '09-24 13:47', done: true },
      { label: '交易完成', time: '10-01 13:47', done: true },
    ],
  },
  {
    id: 'HW202609052011',
    createdAt: '2026-09-05 20:11',
    status: 'completed',
    shopId: 'sh-ningyuan',
    shopName: findShop('sh-ningyuan')!.display,
    items: [item('sku-goji-family', '268g × 3 罐 · 家庭装', 1), item('sku-huangqi', '200g 斜切片', 1)],
    goodsTotal: 307,
    discount: 15,
    freight: 8,
    payTotal: 300,
    payMethod: '支付宝',
    addressSummary: '沈茉 138****6620 · 浙江省杭州市西湖区文三路 168 号 5 幢 1203',
    timeline: [
      { label: '提交订单', time: '09-05 20:11', done: true },
      { label: '支付成功', time: '09-05 20:12', done: true },
      { label: '仓库出库', time: '09-06 16:20', done: true },
      { label: '配送完成', time: '09-08 09:55', done: true },
      { label: '交易完成', time: '09-18 09:55', done: true },
    ],
  },
  {
    id: 'HW202608141045',
    createdAt: '2026-08-14 10:45',
    status: 'closed',
    shopId: 'sh-yunzhiji',
    shopName: findShop('sh-yunzhiji')!.display,
    items: [item('sku-reishi', '60 袋 · 98% 破壁', 1)],
    goodsTotal: 468,
    discount: 0,
    freight: 0,
    payTotal: 0,
    payMethod: '超时未支付',
    addressSummary: '沈茉 138****6620 · 浙江省杭州市西湖区文三路 168 号 5 幢 1203',
    timeline: [
      { label: '提交订单', time: '08-14 10:45', done: true },
      { label: '超时未支付', time: '08-14 11:15', done: true },
      { label: '订单关闭', time: '08-14 11:15', done: true },
    ],
  },
];

export function findOrder(id: string): Order | undefined {
  return orders.find((o) => o.id === id);
}

export const statusTabs = [
  { key: 'all', label: '全部' },
  { key: 'pending_pay', label: '待付款' },
  { key: 'pending_ship', label: '待发货' },
  { key: 'pending_recv', label: '待收货' },
  { key: 'completed', label: '已完成' },
] as const;

export const statusLabel: Record<string, string> = {
  all: '全部',
  pending_pay: '待付款',
  pending_ship: '待发货',
  pending_recv: '待收货',
  completed: '已完成',
  closed: '已关闭',
};

export const addresses: Address[] = [
  { id: 'ad1', name: '沈茉', phone: '13800006620', region: '浙江省 杭州市 西湖区', detail: '文三路 168 号 5 幢 1203', tag: '家', isDefault: true },
  { id: 'ad2', name: '沈文康', phone: '13700000841', region: '浙江省 杭州市 拱墅区', detail: '大关南三苑 3 幢 2 单元 501', tag: '父母', isDefault: false },
  { id: 'ad3', name: '沈茉', phone: '13800006620', region: '浙江省 杭州市 滨江区', detail: '江南大道 4288 号 海威大厦 11 楼 前台', tag: '公司', isDefault: false },
];

export const coupons: Coupon[] = [
  { id: 'cp1', title: '自营满减', line: '满 300 减 30，自营仓商品可用', threshold: 300, value: 30, scope: '海屋严选自营', expires: '2026-10-31', state: 'unused' },
  { id: 'cp2', title: '新客首单', line: '满 100 减 20，限一次', threshold: 100, value: 20, scope: '全站', expires: '2026-10-20', state: 'unused' },
  { id: 'cp3', title: '设备补贴', line: '满 800 减 78，智能监测类目', threshold: 800, value: 78, scope: '智能监测', expires: '2026-11-15', state: 'unused' },
  { id: 'cp4', title: '秋日茶饮券', line: '满 150 减 15', threshold: 150, value: 15, scope: '养生茶饮', expires: '2026-10-12', state: 'unused' },
  { id: 'cp5', title: '会员生日券', line: '满 500 减 50', threshold: 500, value: 50, scope: '全站', expires: '2026-08-31', state: 'expired' },
];

export const favProductIds = ['sku-chenpu', 'sku-reishi', 'sku-bp', 'sku-suanzaoren', 'sku-watch'];

export const memberStats = {
  greeting: '本周监测记录已同步 7 天',
  checkinDays: 12,
  nextLevelGap: 532,
  levels: [
    { name: '银卡', need: 3000, perk: '满 300 减 40 券每月 2 张' },
    { name: '金卡', need: 6000, perk: '随访提醒 + 免费体检报告解读' },
  ],
};
