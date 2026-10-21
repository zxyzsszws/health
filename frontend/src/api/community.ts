import tea from '@/assets/images/banner-herbal-tea.jpg';
import herbs from '@/assets/images/banner-tcm-wellness.jpg';
import devices from '@/assets/images/banner-smart-devices.jpg';
import teaGift from '@/assets/images/p-chenpu-tea-giftbox.jpg';
import goji from '@/assets/images/p-goji-jar.jpg';
import footBath from '@/assets/images/p-mugwort-foot-bath.jpg';
import reishi from '@/assets/images/p-reishi-spore-powder.jpg';
import bpMonitor from '@/assets/images/p-blood-pressure-monitor.jpg';
import scale from '@/assets/images/p-body-fat-scale.jpg';

export interface Post {
  id: string;
  type: 'share' | 'qa';
  title: string;
  content: string;
  author: { name: string; initials: string; tag: string };
  createdAt: string;
  likes: number;
  comments: number;
  media: { src: string; alt: string }[];
  topic: string;
  answered?: number;
  /** 本会话内由当前账号发布，未写入任何存储 */
  local?: boolean;
}

export const posts: Post[] = [
  {
    id: 'p-91',
    type: 'share',
    title: '把下午茶换成陈皮普洱，第三周的变化',
    content:
      '以前下午三四点必犯困，配了十天的陈皮普洱之后没有那种一下子泄气的感觉。体重没怎么动，但晚饭后的腹胀轻了很多。记录贴在下面，供同样久坐的人参考。',
    author: { name: '郑立言', initials: '郑', tag: '痰湿质' },
    createdAt: '2 小时前',
    likes: 341,
    comments: 52,
    media: [{ src: herbs, alt: '碗装的枸杞与切片黄芪摆在石板上' }],
    topic: '养生茶饮',
  },
  {
    id: 'p-90',
    type: 'qa',
    title: '血压计左臂右臂读数差 8 mmHg，该以哪一侧为准？',
    content:
      '家里新买的血压计，连续三天测量，右臂总是比左臂高 6 到 8。医生说初次评估建议两侧都测，之后固定高的一侧。想确认这个做法是否普遍适用。',
    author: { name: '陆维安', initials: '陆', tag: '随访中' },
    createdAt: '5 小时前',
    likes: 68,
    comments: 137,
    media: [],
    topic: '家庭监测',
    answered: 4,
  },
  {
    id: 'p-89',
    type: 'share',
    title: '足浴包用了 30 袋，我把水温计放进了购物车',
    content:
      '艾草包本身没什么神奇，关键在时间。之前随便泡十分钟就擦干了，后来固定 40℃ 泡到后背微潮，入睡时间从四十多分钟缩短到二十分钟左右。别指望一次见效。',
    author: { name: '沈茉', initials: '沈', tag: '气虚质' },
    createdAt: '昨天 21:14',
    likes: 213,
    comments: 46,
    media: [{ src: tea, alt: '玻璃壶把花草茶倒入白瓷杯' }],
    topic: '睡眠',
  },
  {
    id: 'p-88',
    type: 'qa',
    title: '破壁灵芝孢子粉和孢子油是同一个东西吗？',
    content: '客服说孢子油是提炼后的产品，价格贵一倍。想问社区里两种都买过的人，实际体验差别在哪里。',
    author: { name: '何知言', initials: '何', tag: '新会员' },
    createdAt: '昨天 11:32',
    likes: 44,
    comments: 91,
    media: [],
    topic: '滋补膏粉',
    answered: 6,
  },
  {
    id: 'p-87',
    type: 'share',
    title: '八段锦坚持 90 天，晨起血压的变化记录',
    content:
      '每天早上六点半一套完整八段锦，约 18 分钟，配合 35 分钟快走。三个月内体重降了 1.4 kg，晨起收缩压均值从 136 降到 130 左右。停药是绝对不行的，运动只是把基础线往下压。',
    author: { name: '苏明澈', initials: '苏', tag: '高血压前期' },
    createdAt: '3 天前',
    likes: 508,
    comments: 129,
    media: [],
    topic: '运动调理',
  },
];

export const topics = [
  { name: '全部', count: 12840 },
  { name: '养生茶饮', count: 3211 },
  { name: '家庭监测', count: 2890 },
  { name: '睡眠', count: 2153 },
  { name: '运动调理', count: 1806 },
  { name: '艾灸理疗', count: 1442 },
  { name: '滋补膏粉', count: 1338 },
];

export const topicNames = topics.filter((t) => t.name !== '全部').map((t) => t.name);

export const constitutionTags = [
  '平和质',
  '气虚质',
  '阳虚质',
  '阴虚质',
  '痰湿质',
  '湿热质',
  '血瘀质',
  '气郁质',
  '特禀质',
];

/** 演示环境不接文件上传，配图从站内已有的实拍素材中选取 */
export const attachableMedia = [
  { src: teaGift, alt: '深绿色礼盒内两块茶饼与一碟陈皮' },
  { src: goji, alt: '玻璃罐装的干枸杞，深绿罐盖' },
  { src: footBath, alt: '亚麻滤袋与木盘上的干艾草' },
  { src: reishi, alt: '深灰罐装孢子粉与两朵灵芝' },
  { src: bpMonitor, alt: '白色上臂式血压计与灰色袖带' },
  { src: scale, alt: '钢化玻璃面板的智能体脂秤' },
  { src: devices, alt: '血压计、体脂秤与健康手表摆放在浅灰台面上' },
  { src: herbs, alt: '中药材与青瓷茶器摆放在石板台面上' },
];

/** 发帖规范第 2 条的可执行版本：命中即拒绝发布 */
export const bannedClaims = ['根治', '治愈', '包治', '停药', '替代用药', '替代医生'];

export const postLimits = {
  titleMin: 6,
  titleMax: 40,
  bodyMin: 20,
  bodyMax: 1000,
  tagMax: 3,
  tagLen: 8,
  mediaMax: 3,
};

export interface PostDetail extends Post {
  paras: string[];
  views: number;
  favCount: number;
  related: string[];
  table?: { head: string[]; rows: string[][] };
  tags: string[];
}

const extras: Record<string, Omit<PostDetail, keyof Post>> = {
  'p-91': {
    paras: [
      '起因是下午三点必犯困，咖啡喝到第二天心悸。翻了体质测评的结果，痰湿评分偏高，医生建议先把含糖饮料换掉。我选了陈皮普洱，主要是看中它不需要煮，办公室用保温杯焖就能喝。',
      '前五天没什么感觉，第六天开始午后那阵塌陷感变浅了。我没有同时改饮食，所以这个变化至少不是别的变量带来的。体重十二天里只掉了 0.3 kg，不必夸大。',
      '唯一麻烦的是茶渣。公司没有水池，最后我买了独立滤泡装，代价是每泡贵两毛左右。下面这张表是我每天记的，1 到 5 分自己打。',
    ],
    views: 12480,
    favCount: 903,
    related: ['sku-chenpu', 'sku-chenpu-sample'],
    table: {
      head: ['日期', '午后困倦(1-5)', '餐后腹胀(1-5)', '晚间睡眠(h)'],
      rows: [
        ['09-22', '4', '4', '6.4'],
        ['09-26', '3', '3', '6.8'],
        ['09-30', '2', '3', '7.0'],
        ['10-04', '2', '2', '7.2'],
      ],
    },
    tags: ['办公室场景', '十二天记录', '无需煮茶'],
  },
  'p-90': {
    paras: [
      '新机器到手第一天按说明书测了左右臂，右臂 142/88，左臂 134/84。后面三天都是同样的差距，稳定在 6 到 8 mmHg。',
      '社区里说法不一致，有人说以左为准因为离心脏近，也有人说固定高的一侧。医生当时的说法是初次评估两侧都测，之后固定读数较高的一侧，但我没问这个规则是否对所有人都适用。',
      '补充两个条件：我用的是上臂式，袖带位置按刻度调整过；每次测量间隔两分钟，不是连续按。',
    ],
    views: 8213,
    favCount: 411,
    related: ['sku-bp', 'sku-watch'],
    tags: ['血压', '左右臂差', '测量姿势'],
  },
  'p-89': {
    paras: [
      '足浴包本身不神奇，艾草的味道也只是让人安静下来。真正的变量是时间。以前随便泡十分钟就擦干，等于没做。',
      '后来我固定 40℃ 水温、泡到后背微微出汗，大约二十分钟。入睡时间从四十多分钟缩短到二十分钟左右，这是用手表数据对的，不是感觉。',
      '两个细节：水位必须过脚踝三指，只没过脚背没有意义；泡完立刻擦干穿袜，别在空调下站十分钟。别指望一次见效，我大约第七天才出现稳定变化。',
    ],
    views: 9860,
    favCount: 722,
    related: ['sku-footbath', 'sku-suanzaoren'],
    table: {
      head: ['阶段', '入睡耗时', '夜醒次数'],
      rows: [
        ['第一周', '38 分钟', '1.6'],
        ['第三周', '24 分钟', '1.0'],
        ['第五周', '19 分钟', '0.8'],
      ],
    },
    tags: ['睡眠', '水温控制', '五周记录'],
  },
  'p-88': {
    paras: [
      '问客服，回答是孢子油是从孢子粉里提炼的脂溶性部分，主要指标是三萜类，所以价格贵一倍。但客服也说不出实际体验差别。',
      '我自己两种都买过。粉的口感粗糙，有纤维感；油是软胶囊，吞下去没有味道。服用一个月后，粉的这组我更明显感到晨起口干减少，不确定是不是心理作用。',
      '想请两种都长期用过的人说下：你们更看重多糖含量还是三萜含量，检测报告里这两项怎么看。',
    ],
    views: 5120,
    favCount: 233,
    related: ['sku-reishi'],
    tags: ['成分', '价格差', '长期服用'],
  },
  'p-87': {
    paras: [
      '每天早上六点半一套完整八段锦，约 18 分钟，之后快走 35 分钟。这九十天里没有连续中断超过两天。',
      '体重降了 1.4 kg，变化不大。晨起收缩压均值从 136 降到 130 左右，这个是我更在意的数字。舒张压基本没动。',
      '必须说清楚：药一片没减，饮食也只做了减少精制糖这一项。运动只是把基础线往下压，不能替代随访。如果医生让停药，那是医生的判断，不是这张表。',
    ],
    views: 20140,
    favCount: 1680,
    related: ['sku-watch', 'sku-bp'],
    table: {
      head: ['月份', '晨起收缩压均值', '体重(kg)', '打卡天数'],
      rows: [
        ['第 1 月', '136', '70.2', '26'],
        ['第 2 月', '133', '69.4', '28'],
        ['第 3 月', '130', '68.8', '27'],
      ],
    },
    tags: ['八段锦', '血压', '九十天打卡'],
  },
};

export function findPost(id: string): PostDetail | undefined {
  const base = posts.find((p) => p.id === id);
  const extra = extras[id];
  if (!base || !extra) return undefined;
  return { ...base, ...extra };
}

export interface Comment {
  id: string;
  author: { name: string; initials: string; tag: string };
  date: string;
  content: string;
  likes: number;
  floor: number;
  role?: 'author' | 'expert';
  accepted?: boolean;
  children?: { author: string; content: string }[];
}

const commentPool: Omit<Comment, 'id' | 'floor'>[] = [
  { author: { name: '陆维安', initials: '陆', tag: '随访中' }, date: '1 小时前', content: '同问。我也是右臂高 6 左右，后来固定测右臂，医生认可了这个做法。', likes: 24 },
  { author: { name: '程一诺', initials: '程', tag: '气郁质' }, date: '2 小时前', content: '提醒一下袖带高度。我第一次测偏差大，是因为手臂垂在椅子扶手上，比心脏低。', likes: 41 },
  { author: { name: '温以宁', initials: '温', tag: '湿热质' }, date: '3 小时前', content: '两侧差 8 以内算常见，超过 10 建议去做个血管评估，别自己下结论。', likes: 58 },
  { author: { name: '刘言序', initials: '刘', tag: '痰湿质' }, date: '5 小时前', content: '记录方式建议加测量时间，否则趋势没法比。我用的表格是早、晚各一行。', likes: 12 },
  { author: { name: '方既明', initials: '方', tag: '阳虚质' }, date: '昨天 22:40', content: '坚持比方法更重要，这话听着像套话，但确实是这样的。', likes: 33 },
  { author: { name: '叶清让', initials: '叶', tag: '睡眠浅' }, date: '昨天 19:12', content: '楼主的数据很实在，没有夸大效果，这点难得。', likes: 19 },
];

export function commentsFor(postId: string): Comment[] {
  const base = commentPool.slice(0, 4);
  return base.map((c, i) => ({ ...c, id: `${postId}-c${i}`, floor: i + 1 }));
}

export const expertAnswers = [
  {
    name: '市中医院 治未病科',
    initials: '市',
    title: '副主任医师',
    accepted: true,
    content:
      '两侧上臂血压差在 10 mmHg 以内属常见现象。建议固定读数较高的一侧长期随访，并记录测量时间。若双侧差持续超过 10 mmHg，或伴头晕、上肢乏力，应到门诊做进一步评估。',
    likes: 96,
  },
  {
    name: '海屋筹 随访组',
    initials: '海',
    title: '健康管理师',
    accepted: false,
    content:
      '补充操作细节：静坐 5 分钟再测，袖带下缘距肘窝约两指，与心脏同高，同一侧连续测两次间隔 1 到 2 分钟取均值。设备型号不同会影响算法对房颤的提示权重。',
    likes: 44,
  },
];

export const communityGuide = [
  { title: '写清条件', line: '设备型号、测量时间、持续天数，缺一项回答质量就下降。' },
  { title: '不催疗效', line: '记录本身比结论有价值，请避免宣称根治或替代用药。' },
  { title: '药物问题找医生', line: '涉及加减药的问题，平台不做判断，只帮你就诊前整理数据。' },
];
