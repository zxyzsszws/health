import type { TongueAnalysis } from '@/types/ai';

export const latestAnalysis: TongueAnalysis = {
  tongueColor: '淡白',
  tongueShape: '胖大，边有齿痕',
  coatingColor: '白',
  coatingThickness: '腻',
  toothMark: '中度',
  sublingualVein: '轻度迂曲',
  syndrome: '气虚质兼痰湿',
  confidence: 87.4,
  capturedAt: '2026-10-08 07:42',
  device: 'iPhone 15 前置',
  light: '自然散射光，色温偏中性',
  scores: [
    { name: '气虚质', score: 78 },
    { name: '痰湿质', score: 65 },
    { name: '阳虚质', score: 43 },
    { name: '平和质', score: 34 },
    { name: '湿热质', score: 29 },
    { name: '气郁质', score: 24 },
    { name: '阴虚质', score: 19 },
    { name: '血瘀质', score: 16 },
    { name: '特禀质', score: 11 },
  ],
  summary:
    '舌色偏淡、舌体胖大伴齿痕，苔白腻，符合气虚推动无力、水湿内停的表现。当前未见明显热象，调理以益气健脾、化湿为主，宜循序渐进。',
};

export const history = [
  { id: 't-1', date: '10-08 07:42', syndrome: '气虚质兼痰湿', confidence: 87.4, status: 'analyzed' },
  { id: 't-2', date: '10-01 07:55', syndrome: '气虚质兼痰湿', confidence: 82.1, status: 'analyzed' },
  { id: 't-3', date: '09-20 21:14', syndrome: '痰湿质', confidence: 74.6, status: 'analyzed' },
  { id: 't-4', date: '09-12 08:03', syndrome: '判定失败', confidence: 0, status: 'failed' },
];

export const captureSteps = [
  '舌体自然伸出，舌尖轻抵下唇',
  '舌面朝向镜头，避免反光',
  '背景使用纯白或浅灰',
  '张口幅度以能拍全舌面为准',
];
