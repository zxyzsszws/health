import type {
  Banner,
  BrandShop,
  CategoryNode,
  Product,
  ProductDetailInfo,
  Review,
  SkuGroup,
} from '@/types/shop';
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

export const banners: Banner[] = [
  {
    id: 'b1',
    title: '秋燥先养阴，一箱陈皮普洱',
    body: '新会 10 年陈皮配云南古树熟普，礼盒两份装。',
    action: '看礼盒',
    image: bannerTcm,
    imageAlt: '中药材与青瓷茶器摆放在石板台面上',
  },
  {
    id: 'b2',
    title: '把血压计搬进手机里',
    body: '家庭监测设备直连健康档案，测量记录自动同步。',
    action: '逛智能监测',
    image: bannerDevice,
    imageAlt: '血压计、体脂秤与健康手表摆放在浅灰台面上',
  },
  {
    id: 'b3',
    title: '舌象拍一张，调理方案跟着走',
    body: 'AI 舌诊给出体质倾向，商品按方案配好。',
    action: '拍舌象',
    image: bannerTea,
    imageAlt: '玻璃壶将花草茶倒入白瓷杯中',
  },
];

export const categories: CategoryNode[] = [
  {
    id: 'c1',
    name: '养生茶饮 · 滋补膏粉',
    icon: 'tea-hot',
    children: [
      { name: '陈皮普洱', hot: true },
      { name: '玫瑰花冠茶' },
      { name: '酸枣仁百合茶', hot: true },
      { name: '秋梨膏' },
      { name: '玉竹生津膏' },
    ],
  },
  {
    id: 'c2',
    name: '艾灸理疗 · 足浴',
    icon: 'flame',
    children: [
      { name: '艾草足浴包', hot: true },
      { name: '随身灸盒' },
      { name: '蕲艾条' },
      { name: '肩颈热敷贴' },
      { name: '经络按摩梳' },
    ],
  },
  {
    id: 'c3',
    name: '智能监测设备',
    icon: 'activity',
    children: [
      { name: '上臂式血压计', hot: true },
      { name: '体脂秤' },
      { name: '血氧仪' },
      { name: '血糖试纸' },
      { name: '健康手表' },
    ],
  },
  {
    id: 'c4',
    name: '药食同源 · 干货',
    icon: 'leaf',
    children: [
      { name: '中宁枸杞', hot: true },
      { name: '长白山黄芪' },
      { name: '芡实薏米' },
      { name: '茯苓块' },
      { name: '桑葚干' },
    ],
  },
  {
    id: 'c5',
    name: '睡眠 · 情绪',
    icon: 'moon-stars',
    children: [
      { name: '酸枣仁膏' },
      { name: '沉香香插' },
      { name: '重力眼罩' },
      { name: '白噪音机' },
    ],
  },
  {
    id: 'c6',
    name: '运动 · 太极器械',
    icon: 'shuffle',
    children: [
      { name: '八段锦教学卡' },
      { name: '筋膜球' },
      { name: '太极服' },
      { name: '握力器' },
    ],
  },
];

export const products: Product[] = [
  {
    id: 'sku-chenpu',
    name: '新会陈皮普洱礼盒 250g × 2',
    subtitle: '十年陈皮配古树熟普，煮饮两宜',
    category: '养生茶饮',
    brand: '海屋严选',
    price: 268,
    listPrice: 368,
    stock: 186,
    sold: 326,
    rating: 4.8,
    tags: ['包邮', '礼盒'],
    image: teaGift,
    imageAlt: '深绿色礼盒内两块茶饼与一碟陈皮',
    tall: true,
  },
  {
    id: 'sku-goji',
    name: '中宁枸杞 268g 玻璃罐装',
    subtitle: '头茬大果，免洗直食',
    category: '药食同源',
    brand: '宁原',
    price: 79.9,
    listPrice: 99,
    stock: 640,
    sold: 2841,
    rating: 4.7,
    tags: ['回头客多'],
    image: goji,
    imageAlt: '玻璃罐装的干枸杞，深绿罐盖',
  },
  {
    id: 'sku-footbath',
    name: '艾草生姜足浴包 30 袋',
    subtitle: '独立滤袋，40℃ 温水泡 20 分钟',
    category: '艾灸理疗',
    brand: '九艾堂',
    price: 118,
    listPrice: 158,
    stock: 320,
    sold: 1560,
    rating: 4.9,
    tags: ['季节款'],
    image: footBath,
    imageAlt: '亚麻滤袋与木盘上的干艾草',
  },
  {
    id: 'sku-reishi',
    name: '破壁灵芝孢子粉 60 袋',
    subtitle: '低温破壁，独立小袋分装',
    category: '滋补膏粉',
    brand: '云芝记',
    price: 468,
    listPrice: 598,
    stock: 74,
    sold: 412,
    rating: 4.8,
    tags: ['高复购'],
    image: reishi,
    imageAlt: '深灰罐装孢子粉与两朵灵芝',
    tall: true,
  },
  {
    id: 'sku-bp',
    name: '微衡 上臂式电子血压计 BP-320',
    subtitle: '不规则脉波提示，可存 2 × 99 组记录',
    category: '智能监测',
    brand: '微衡',
    price: 299,
    listPrice: 399,
    stock: 143,
    sold: 1904,
    rating: 4.6,
    tags: ['可连档案'],
    image: bpMonitor,
    imageAlt: '白色上臂式血压计与灰色袖带',
  },
  {
    id: 'sku-scale',
    name: '泊野 智能体脂秤 S2',
    subtitle: '14 项身体数据，双频测量',
    category: '智能监测',
    brand: '泊野',
    price: 199,
    listPrice: 259,
    stock: 512,
    sold: 3120,
    rating: 4.5,
    tags: ['爆款'],
    image: scale,
    imageAlt: '钢化玻璃面板的智能体脂秤',
  },
  {
    id: 'sku-watch',
    name: '知微 健康手表 S3',
    subtitle: '连续心率与血氧，睡眠分期',
    category: '智能监测',
    brand: '知微',
    price: 899,
    listPrice: 1099,
    stock: 58,
    sold: 758,
    rating: 4.7,
    tags: ['新品', '12 期免息'],
    image: watch,
    imageAlt: '石墨色表壳配玉绿表带的健康手表',
    tall: true,
  },
];

export const promoTiles = { tcm: bannerTcm, device: bannerDevice, tea: bannerTea };

/* 同图不同规格、以及长尾类目 SKU，用于列表页与推荐流的真实分布 */
export const extraListings: Product[] = [
  {
    id: 'sku-chenpu-sample',
    name: '新会陈皮普洱 试饮装 6 泡',
    subtitle: '礼盒同款茶料，先尝后囤',
    category: '养生茶饮',
    brand: '海屋严选',
    price: 68,
    listPrice: 88,
    stock: 420,
    sold: 1204,
    rating: 4.6,
    tags: ['小样', '包邮'],
    image: teaGift,
    imageAlt: '深绿色礼盒内两块茶饼与一碟陈皮',
  },
  {
    id: 'sku-meigui',
    name: '平阴玫瑰花冠茶 40g 罐装',
    subtitle: '低温烘干，一朵一杯',
    category: '养生茶饮',
    brand: '花间集',
    price: 59,
    listPrice: 79,
    stock: 260,
    sold: 963,
    rating: 4.7,
    tags: ['疏解'],
    image: bannerTea,
    imageAlt: '玻璃壶将花草茶倒入白瓷杯中',
  },
  {
    id: 'sku-suanzaoren',
    name: '酸枣仁百合茶 30 袋',
    subtitle: '睡前一小时，温水焖 5 分钟',
    category: '养生茶饮',
    brand: '安神局',
    price: 128,
    listPrice: 168,
    stock: 148,
    sold: 782,
    rating: 4.8,
    tags: ['睡眠浅', '回头客多'],
    image: footBath,
    imageAlt: '亚麻滤袋与木盘上的干草本',
    tall: true,
  },
  {
    id: 'sku-goji-family',
    name: '中宁枸杞 268g × 3 罐 家庭装',
    subtitle: '一罐厨房，一罐办公室',
    category: '药食同源',
    brand: '宁原',
    price: 219,
    listPrice: 297,
    stock: 96,
    sold: 640,
    rating: 4.7,
    tags: ['囤货装', '包邮'],
    image: goji,
    imageAlt: '玻璃罐装的干枸杞，深绿罐盖',
  },
  {
    id: 'sku-huangqi',
    name: '长白山黄芪片 200g',
    subtitle: '斜切薄片，豆香明显',
    category: '药食同源',
    brand: '关药行',
    price: 88,
    listPrice: 118,
    stock: 310,
    sold: 1421,
    rating: 4.6,
    tags: ['补气'],
    image: bannerTcm,
    imageAlt: '中药材与青瓷茶器摆放在石板台面上',
  },
  {
    id: 'sku-oximeter',
    name: '知微 指夹式脉搏血氧仪 AX-1',
    subtitle: '血氧与脉率同屏，3 秒读数',
    category: '智能监测',
    brand: '知微',
    price: 99,
    listPrice: 139,
    stock: 540,
    sold: 2260,
    rating: 4.5,
    tags: ['可连档案'],
    image: bpMonitor,
    imageAlt: '白色上臂式血压计与灰色袖带',
  },
  {
    id: 'sku-watch-elder',
    name: '知微 健康手表 S3 长辈版',
    subtitle: '大字体、跌倒提醒、远程查看',
    category: '智能监测',
    brand: '知微',
    price: 749,
    listPrice: 949,
    stock: 42,
    sold: 268,
    rating: 4.6,
    tags: ['长辈模式'],
    image: watch,
    imageAlt: '石墨色表壳配玉绿表带的健康手表',
  },
];

export const allListings: Product[] = [...products, ...extraListings];

export const quickEntries = [
  { label: 'AI 舌诊', icon: 'scan', to: '/ai/tongue', hint: '3 秒出体质' },
  { label: '体质测评', icon: 'list-checks', to: '/health' },
  { label: '健康档案', icon: 'file-text', to: '/health' },
  { label: '领券中心', icon: 'ticket', to: '/shop' },
  { label: '养生社区', icon: 'chats-circle', to: '/community' },
  { label: '每日签到', icon: 'calendar-check', to: '/shop' },
  { label: '积分商城', icon: 'coins', to: '/shop' },
  { label: '问诊预约', icon: 'user-focus', to: '/shop' },
];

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

export function findProduct(id: string): Product {
  const hit = products.find((p) => p.id === id);
  if (!hit) throw new Error(`unknown product ${id}`);
  return hit;
}

export function findListing(id: string): Product | undefined {
  return allListings.find((p) => p.id === id);
}

/* ---------- 商详：按类目补齐规格、参数与服务 ---------- */

type CategoryKey = '养生茶饮' | '药食同源' | '艾灸理疗' | '滋补膏粉' | '智能监测';

interface CategoryTemplate {
  skuGroups: SkuGroup[];
  attributes: (p: Product) => { label: string; value: string }[];
  services: { icon: string; title: string; line: string }[];
  highlights: { title: string; body: string }[];
  sections: { title: string; paras: string[] }[];
  scenes: { src: string; alt: string }[];
}

const sceneSet = [
  { src: bannerTcm, alt: '中药材与青瓷茶器摆放在石板台面上' },
  { src: bannerTea, alt: '玻璃壶将花草茶倒入白瓷杯中' },
  { src: bannerDevice, alt: '血压计、体脂秤与健康手表摆放在浅灰台面上' },
];

const sharedServices = [
  { icon: 'seal-check', title: '批次检验', line: '出厂报告随单可查' },
  { icon: 'truck', title: '自营仓发货', line: '满 199 元包邮，24 小时内出库' },
  { icon: 'arrows-clockwise', title: '7 天无理由', line: '拆封可退，运费险已含' },
  { icon: 'shield-check', title: '数据隔离', line: '设备绑定后记录仅本机与你的账号可读' },
];

const categoryTemplates: Record<CategoryKey, CategoryTemplate> = {
  养生茶饮: {
    skuGroups: [
      { name: '规格', values: [{ name: '试饮 6 泡', priceDelta: -60 }, { name: '250g 罐装' }, { name: '礼盒 250g × 2', priceDelta: 88 }] },
      { name: '烘焙度', values: [{ name: '中度（花果香）' }, { name: '足火（陈香）' }] },
    ],
    attributes: (p) => [
      { label: '净含量', value: '250 g / 罐' },
      { label: '配料', value: p.tags.includes('礼盒') ? '陈皮、云南大叶种熟普' : '陈皮、熟普' },
      { label: '产地', value: '广东新会 · 云南普洱' },
      { label: '保质期', value: '18 个月，避光常温存放' },
      { label: '冲泡', value: '100℃ 醒茶一道，焖 3 分钟' },
      { label: '建议人群', value: '气虚质、痰湿质日常代茶' },
    ],
    services: sharedServices,
    highlights: [
      { title: '先尝后囤', body: '试饮装与礼盒同料同批，口感一致再买大规格。' },
      { title: '煮饮两宜', body: '壶煮 5 分钟汤色更深，杯焖 3 分钟香气更扬。' },
      { title: '随单附报告', body: '农残与微生物两项检测，扫码看当批原文。' },
    ],
    sections: [
      { title: '选料', paras: ['陈皮取新会梅江等核心产区，10 年以上自然陈化，油室饱满。熟普选云南勐海春料，春堆发酵 45 天。', '开袋应先闻陈香而非酸馊，汤色橙红透亮为合格。'] },
      { title: '日常用法', paras: ['上午 10 点后饮用，一天不超过 800 ml。空腹与睡前两小时不建议。', '午后犯困、餐后半腹胀的人群更合适，作为含糖饮料的替代。'] },
      { title: '存放提醒', paras: ['罐内附干燥包，取茶后即刻封口。南方梅雨季建议冷藏并两周内喝完。'] },
    ],
    scenes: [sceneSet[1], sceneSet[0]],
  },
  药食同源: {
    skuGroups: [
      { name: '规格', values: [{ name: '268g 单罐' }, { name: '268g × 3 罐', priceDelta: 140, stock: 96 }, { name: '500g 家庭装', priceDelta: 120 }] },
      { name: '等级', values: [{ name: '头茬大果 180 粒/50g' }, { name: '二级果 220 粒/50g', priceDelta: -12 }] },
    ],
    attributes: (p) => [
      { label: '净含量', value: '268 g / 罐' },
      { label: '原料产地', value: p.brand === '宁原' ? '宁夏中宁' : '甘肃民勤' },
      { label: '采收', value: '头茬鲜采，低温烘干' },
      { label: '配料', value: '枸杞（无添加）' },
      { label: '保质期', value: '12 个月' },
      { label: '食用方式', value: '干嚼 10 g / 天，或泡水' },
    ],
    services: sharedServices,
    highlights: [
      { title: '免洗直食', body: '洁净车间直接灌装，开罐即食不需再冲。' },
      { title: '按批留样', body: '每批留样 24 个月，出问题可回溯到田块。' },
      { title: '小袋分装可选', body: '办公场景可备注换 10 g × 26 独立袋。' },
    ],
    sections: [
      { title: '怎么看品质', paras: ['果形偏长、顶端有白点、捏之不粘手为正常。结块发黑请停止食用。', '泡水后上浮率高属正常现象，糖分低的产品反而下沉快。'] },
      { title: '建议摄入量', paras: ['成人每日 10 至 20 g。感冒发热、腹泻期间暂停。'] },
      { title: '存放提醒', paras: ['开封后冷藏并在 60 天内食用完毕，避免吸潮结块。'] },
    ],
    scenes: [sceneSet[0], sceneSet[1]],
  },
  艾灸理疗: {
    skuGroups: [
      { name: '规格', values: [{ name: '10 袋体验装', priceDelta: -78 }, { name: '30 袋', stock: 320 }, { name: '60 袋季卡', priceDelta: 96 }] },
      { name: '配方', values: [{ name: '艾草生姜（温）' }, { name: '艾草益母草', priceDelta: 10 }] },
    ],
    attributes: (p) => [
      { label: '单袋克重', value: '30 g' },
      { label: '主料', value: '蕲春艾叶（三年陈）、生姜片' },
      { label: '辅料', value: p.brand === '九艾堂' ? '花椒、艾柄粉碎物' : '艾叶粗粉' },
      { label: '滤袋材质', value: '无纺布，可整袋取出' },
      { label: '使用方法', value: '40℃ 温水泡 20 分钟，泡至后背微潮' },
      { label: '禁忌', value: '皮肤破损、妊娠期、糖尿病足患者禁用' },
    ],
    services: sharedServices.slice(0, 3).concat([{ icon: 'first-aid', title: '使用提醒', line: '水温不超过 45℃，长者需家人陪同' }]),
    highlights: [
      { title: '关键在时长', body: '十分钟基本无效，20 分钟到微潮才够。' },
      { title: '独立滤袋', body: '一袋一次，不重复使用，浴桶不留渣。' },
      { title: '三年陈艾', body: '新艾刺激性大，陈艾出温更稳。' },
    ],
    sections: [
      { title: '为什么是 40℃', paras: ['低于 38℃ 血管扩张不足，高于 45℃ 有低温烫伤风险。建议配一支水温计。', '水位过脚踝三指，泡至额头微微出汗即止。'] },
      { title: '节奏', paras: ['连泡 5 天停 2 天，一个季度约 60 袋。睡前一小时完成。'] },
      { title: '不适合的情况', paras: ['饭后半小时内、饮酒后、皮肤有伤口或炎症时不要泡。'] },
    ],
    scenes: [sceneSet[0], sceneSet[2]],
  },
  滋补膏粉: {
    skuGroups: [
      { name: '规格', values: [{ name: '30 袋', priceDelta: -180 }, { name: '60 袋' }, { name: '90 袋', priceDelta: 168, stock: 20 }] },
      { name: '破壁率', values: [{ name: '98% 低温破壁' }, { name: '99% 超细', priceDelta: 60 }] },
    ],
    attributes: (p) => [
      { label: '净含量', value: '1.5 g × 60 袋' },
      { label: '原料', value: '段木栽培灵芝孢子' },
      { label: '工艺', value: '低温物理破壁，酶解辅助' },
      { label: '破壁率', value: '≥ 98%（第三方检测报告随单）' },
      { label: '食用方式', value: '温水或米粥调服，早餐前 30 分钟' },
      { label: '保质期', value: '24 个月，避光常温' },
    ],
    services: sharedServices,
    highlights: [
      { title: '独立小袋', body: '1.5 g 一袋，避免开罐后氧化结块。' },
      { title: '批批送检', body: '破壁率、多糖与三萜含量，报告可下载。' },
      { title: '不加辅料', body: '配料表只有孢子粉一项。' },
    ],
    sections: [
      { title: '孢子粉与孢子油', paras: ['孢子粉是全粉破壁，含纤维与多糖；孢子油是脂溶性提取物，价格高出一个量级。两者不是替代关系。', '本商品为全粉。'] },
      { title: '起效节奏', paras: ['连续 4 周为一个观察周期，主要记录睡眠时长与晨起疲劳感。' ] },
      { title: '注意', paras: ['手术前后一周停用。正在服用抗凝药物请先咨询主诊医师。' ] },
    ],
    scenes: [sceneSet[0], sceneSet[1]],
  },
  智能监测: {
    skuGroups: [
      { name: '版本', values: [{ name: '标准版' }, { name: '长辈版（大字体）', priceDelta: -40 }, { name: '医护版（含云端报表）', priceDelta: 300, stock: 12 }] },
      { name: '配件', values: [{ name: '单机' }, { name: '加备用袖带', priceDelta: 45 }, { name: '加收纳盒与电源', priceDelta: 78 }] },
    ],
    attributes: (p) => [
      { label: '测量精度', value: p.brand === '微衡' ? '压力 ±3 mmHg，脉率 ±5%' : '血氧 ±2%，心率 ±3 次/分' },
      { label: '存储', value: '2 × 99 组，双用户独立记录' },
      { label: '连接', value: '蓝牙 5.0，直连海屋筹 App' },
      { label: '供电', value: '4 节 7 号电池，约 300 次测量' },
      { label: '腕带/袖带', value: '适配 22 至 32 cm' },
      { label: '保修', value: '2 年主机保修，7 天无理由' },
    ],
    services: sharedServices,
    highlights: [
      { title: '自动进档案', body: '测量完成即写入健康档案趋势图，不必手抄。' },
      { title: '不规则脉波提示', body: '连续三次异常会建议就医复查。' },
      { title: '长辈可远程看', body: '授权后子女可查看记录，看不到其他健康数据。' },
    ],
    sections: [
      { title: '怎么测才准', paras: ['固定同一只手臂（取读数较高的一侧），静坐 5 分钟，袖带下缘距肘窝两指，与心脏同高。', '晨起服药前与睡前各一次，记录才有对比意义。'] },
      { title: '数据去向', paras: ['设备端不联网，仅通过你的 App 同步。云端存储加密，不用于广告画像。' ] },
      { title: '何时该复诊', paras: ['家庭均值持续高于 135/85，或出现明显头晕胸闷，请按医嘱复查而不是自行调药。' ] },
    ],
    scenes: [sceneSet[2], sceneSet[0]],
  },
};

const reviewPool: Omit<Review, 'id'>[] = [
  { author: { name: '郑立言', initials: '郑', tag: '痰湿质' }, rating: 5, date: '2026-10-05', specs: '标准规格', content: '第二次买。下午三点不再靠咖啡撑着，餐后腹胀轻了一些。汤色确实透亮，没有碎末。', likes: 62, media: [sceneSet[0]] },
  { author: { name: '沈茉', initials: '沈', tag: '气虚质' }, rating: 5, date: '2026-10-02', specs: '标准规格', content: '包装里附了当批检测报告的二维码，扫码能看到数值，这点比之前买的杂牌放心。', likes: 41 },
  { author: { name: '苏明澈', initials: '苏', tag: '高血压前期' }, rating: 4, date: '2026-09-28', specs: '标准规格', content: '整体满意，扣一星是因为说明书字号偏小，长辈看要戴眼镜。客服第二天寄了大字版。', likes: 36, reply: '感谢反馈，大字版说明书已随新批次全部更换。' },
  { author: { name: '何知言', initials: '何', tag: '新会员' }, rating: 5, date: '2026-09-25', specs: '大规格', content: '先买的试饮装，确认口味后才囤的礼盒。物流两天到，外包装完好。', likes: 28 },
  { author: { name: '陆维安', initials: '陆', tag: '随访中' }, rating: 4, date: '2026-09-21', specs: '标准规格', content: '读数稳定，和医院水银柱对比差在 4 以内。蓝牙同步偶尔要重连一次。', likes: 33 },
  { author: { name: '方既明', initials: '方', tag: '阳虚质' }, rating: 5, date: '2026-09-18', specs: '标准规格', content: '按说明泡到后背微潮，入睡确实快了。不是立刻见效的东西，坚持两周才有感觉。', likes: 55 },
  { author: { name: '叶清让', initials: '叶', tag: '睡眠浅' }, rating: 3, date: '2026-09-15', specs: '小规格', content: '对我没什么变化，可能体质不对。退货运费险直接抵扣了，没扯皮。', likes: 17 },
  { author: { name: '程一诺', initials: '程', tag: '气郁质' }, rating: 5, date: '2026-09-11', specs: '大规格', content: '给父母买的，教一次就会用。远程授权能看记录，够用了。', likes: 47 },
  { author: { name: '温以宁', initials: '温', tag: '湿热质' }, rating: 4, date: '2026-09-08', specs: '标准规格', content: '品质对得起价格，就是希望出个更小的旅行装。', likes: 12 },
  { author: { name: '刘言序', initials: '刘', tag: '痰湿质' }, rating: 5, date: '2026-09-04', specs: '礼盒', content: '送人用的，外包装没有过度堆料，礼盒可以二次利用。', likes: 23 },
];

function hashSeed(seed: string): number {
  let h = 2166136261;
  for (let i = 0; i < seed.length; i += 1) {
    h ^= seed.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return Math.abs(h);
}

export function reviewsFor(id: string): Review[] {
  const seed = hashSeed(id);
  const take = 4 + (seed % 3);
  const start = seed % reviewPool.length;
  return Array.from({ length: take }, (_, i) => {
    const base = reviewPool[(start + i) % reviewPool.length];
    return { ...base, id: `${id}-rv-${i}`, specs: `${base.specs}` };
  });
}

const brandShops: BrandShop[] = [
  { id: 'sh-haiwu', name: '海屋严选', display: '海屋严选自营店', tag: '平台自营', tagline: '自建溯源，批次检验报告随单', place: '浙江 杭州', since: '2021', followers: 186420, positiveRate: 98.2, shipHours: 24, image: bannerTcm, imageAlt: '中药材摆拍横幅', qualifications: [
        { label: '营业执照', value: '杭州市场监管 · 长期' },
        { label: '食品经营许可证', value: '有效期至 2029-06' },
        { label: '第三方检测报告', value: '每批随单，最近一批 2026-09-28' },
      ], notices: ['自营仓发货，满 199 包邮', '支持到货 30 天内质量换新'] },
  { id: 'sh-ningyuan', name: '宁原', display: '宁原枸杞官方旗舰店', tag: '产地直供', tagline: '中宁枸杞，头茬鲜采', place: '宁夏 中宁', since: '2016', followers: 92180, positiveRate: 97.6, shipHours: 36, image: goji, imageAlt: '中宁枸杞罐装实拍', qualifications: [
      { label: '营业执照', value: '中宁市场监管 · 长期' },
      { label: '食用农产品合格证', value: '每批随货' },
      { label: '地理标志授权', value: '中宁枸杞 · 2026 年度' },
    ], notices: ['产地仓直发，48 小时内出库', '开封后结块可申请换新'] },
  { id: 'sh-jiuitang', name: '九艾堂', display: '九艾堂蕲艾专营', tag: '产地直供', tagline: '蕲春艾草，三年陈', place: '湖北 蕲春', since: '2014', followers: 61340, positiveRate: 96.8, shipHours: 48, image: bannerTea, imageAlt: '花草茶冲泡横幅', qualifications: [
      { label: '营业执照', value: '蕲春市场监管 · 长期' },
      { label: '消毒产品备案', value: '鄂卫消备字 2024-0xx' },
      { label: '艾叶来源追溯凭证', value: '蕲春产地仓直连' },
    ], notices: ['随单附水温对照卡', '皮肤破损禁用，请先阅读禁忌'] },
  { id: 'sh-weiheng', name: '微衡', display: '微衡医疗官方旗舰店', tag: '品牌直营', tagline: '家庭监测设备，误差 ±3 mmHg', place: '江苏 苏州', since: '2013', followers: 214880, positiveRate: 97.1, shipHours: 24, image: bannerDevice, imageAlt: '血压计与体脂秤横幅', qualifications: [
      { label: '营业执照', value: '苏州市场监管 · 长期' },
      { label: '二类医疗器械经营备案', value: '苏苏械经营备 2019-0xx' },
      { label: '制造许可证', value: '苏械注准 20182070xxx' },
    ], notices: ['主机两年保修', '可对接院内随访报表'] },
  { id: 'sh-zhiwei', name: '知微', display: '知微可穿戴官方店', tag: '品牌直营', tagline: '连续心率与血氧，睡眠分期', place: '广东 深圳', since: '2018', followers: 143520, positiveRate: 96.4, shipHours: 24, image: watch, imageAlt: '石墨色表壳配表带的健康手表', qualifications: [
      { label: '营业执照', value: '深圳市场监管 · 长期' },
      { label: '无线电型号核准', value: 'CMIIT ID 2023CPxxx' },
      { label: '数据合规评估', value: '第三方年审 · 2026-04' },
    ], notices: ['支持 12 期免息', '长辈版可远程授权查看'] },
  { id: 'sh-boye', name: '泊野', display: '泊野秤具旗舰店', tag: '品牌直营', tagline: '14 项身体数据，双频测量', place: '浙江 永康', since: '2019', followers: 78240, positiveRate: 95.9, shipHours: 48, image: scale, imageAlt: '钢化玻璃面板的智能体脂秤', qualifications: [
      { label: '营业执照', value: '永康市场监管 · 长期' },
      { label: '计量器具型式批准', value: '浙计制 2019-0xx' },
    ], notices: ['体内植入起搏器者禁用'] },
  { id: 'sh-yunzhiji', name: '云芝记', display: '云芝记滋补专营店', tag: '严选分销', tagline: '低温破壁，独立小袋分装', place: '吉林 白山', since: '2017', followers: 39860, positiveRate: 96.7, shipHours: 48, image: reishi, imageAlt: '深灰罐装孢子粉与两朵灵芝', qualifications: [
      { label: '营业执照', value: '白山市场监管 · 长期' },
      { label: '保健食品经营备案', value: '吉食健备 2017-0xx' },
      { label: '破壁率检测报告', value: '≥ 98%，2026-08 批次' },
    ], notices: ['手术前后一周停用'] },
  { id: 'sh-guanyao', name: '关药行', display: '关药行北参店', tag: '产地直供', tagline: '长白山黄芪，斜切薄片', place: '吉林 抚松', since: '2015', followers: 25410, positiveRate: 95.2, shipHours: 48, image: bannerTcm, imageAlt: '中药材摆拍横幅', qualifications: [
      { label: '营业执照', value: '抚松市场监管 · 长期' },
      { label: '食用农产品合格证', value: '每批随货' },
    ], notices: ['按等级分装，可指定切片厚度'] },
  { id: 'sh-huajianji', name: '花间集', display: '花间集花草茶', tag: '严选分销', tagline: '平阴玫瑰，一朵一杯', place: '山东 平阴', since: '2020', followers: 18620, positiveRate: 96.1, shipHours: 48, image: bannerTea, imageAlt: '花草茶冲泡横幅', qualifications: [
      { label: '营业执照', value: '平阴市场监管 · 长期' },
      { label: '食品经营许可证', value: '有效期至 2028-11' },
    ], notices: ['低温烘干，花萼易碎，运输有缓冲层'] },
  { id: 'sh-anshenju', name: '安神局', display: '安神局草本茶铺', tag: '严选分销', tagline: '睡前一小时，温水焖 5 分钟', place: '河北 邢台', since: '2022', followers: 12980, positiveRate: 94.8, shipHours: 48, image: footBath, imageAlt: '亚麻滤袋与木盘上的干草本', qualifications: [
      { label: '营业执照', value: '邢台市场监管 · 长期' },
      { label: '食品经营许可证', value: '有效期至 2027-05' },
    ], notices: ['不含咖啡因，与安眠类药物同服请咨询医师'] },
];

export { brandShops };

export function findShop(id: string): BrandShop | undefined {
  return brandShops.find((s) => s.id === id);
}

export function shopForProduct(p: Product): BrandShop {
  return brandShops.find((s) => s.name === p.brand) ?? brandShops[0];
}

export function shopProducts(shopId: string): Product[] {
  const shop = findShop(shopId);
  if (!shop) return [];
  return allListings.filter((p) => p.brand === shop.name);
}

export function productDetail(id: string): ProductDetailInfo | undefined {
  const base = findListing(id);
  if (!base) return undefined;
  const tpl = categoryTemplates[base.category as CategoryKey] ?? categoryTemplates['养生茶饮'];
  const reviews = reviewsFor(base.id);
  const positive = reviews.filter((r) => r.rating >= 4).length;
  const kitMatches = constitutionKits
    .filter((k) => k.products.includes(base.id))
    .map((k) => ({ constitution: k.name, line: k.line, score: 60 + (hashSeed(k.id + base.id) % 32) }));
  const shop = shopForProduct(base);

  return {
    ...base,
    gallery: [{ src: base.image, alt: base.imageAlt }, ...tpl.scenes],
    skuGroups: tpl.skuGroups,
    attributes: tpl.attributes(base),
    services: tpl.services,
    highlights: tpl.highlights,
    sections: tpl.sections,
    shopId: shop.id,
    positiveRate: Math.round((positive / reviews.length) * 1000) / 10,
    reviewCount: Math.round(base.sold * 0.12) + reviews.length,
    reviewTags: buildReviewTags(base, reviews),
    matching: kitMatches.length ? kitMatches : [{ constitution: '平和质', line: '日常保健，无需针对性调理', score: 52 }],
  };
}

function buildReviewTags(p: Product, reviews: Review[]): ProductDetailInfo['reviewTags'] {
  const seeds = ['品质稳定', '包装扎实', '效果可感', '物流快', '说明清楚', '复购'];
  const neg = reviews.some((r) => r.rating <= 3) ? [{ name: '有改进空间', count: 3, sentiment: 'neg' as const }] : [];
  const base = seeds.map((name, i) => ({
    name,
    count: Math.max(4, Math.round(p.sold * 0.03) - i * 7),
    sentiment: 'pos' as const,
  }));
  return [...base, ...neg];
}

export const brands: { shopId: string; name: string; line: string; tag: string; image: string; imageAlt: string }[] = [
  'sh-haiwu',
  'sh-weiheng',
  'sh-jiuitang',
  'sh-ningyuan',
].map((id) => {
  const s = findShop(id)!;
  return { shopId: s.id, name: s.name, line: s.tagline, tag: s.tag, image: s.image, imageAlt: s.imageAlt };
});
