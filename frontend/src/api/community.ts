import tea from '@/assets/images/banner-herbal-tea.jpg';
import herbs from '@/assets/images/banner-tcm-wellness.jpg';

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
