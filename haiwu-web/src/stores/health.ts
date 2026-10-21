import { defineStore } from 'pinia'
import type { CareGroup, Constitution, Reminder, TongueAspect } from '@/types/health'

const ELEMENT_COLOR: Record<string, string> = {
  wood: 'var(--el-wood)',
  fire: 'var(--el-fire)',
  earth: 'var(--el-earth)',
  metal: 'var(--el-metal)',
  water: 'var(--el-water)',
}

export const useHealthStore = defineStore('health', {
  state: () => ({
    profile: {
      name: '沈昭',
      age: 32,
      height: '168.0',
      weight: '54.5',
      streakDays: 128,
      todayChips: 3,
      primaryConstitution: '气虚质',
      secondaryConstitution: '阳虚质',
    },
    constitutions: [
      { code: 'qixu', name: '气虚质', element: 'earth', elementLabel: '土', score: 72, prevScore: 79, dominant: true },
      { code: 'yangxu', name: '阳虚质', element: 'water', elementLabel: '水', score: 58, prevScore: 63 },
      { code: 'qiyu', name: '气郁质', element: 'wood', elementLabel: '木', score: 44, prevScore: 41 },
      { code: 'tanhu', name: '痰湿质', element: 'earth', elementLabel: '土', score: 40, prevScore: 46 },
      { code: 'yinxu', name: '阴虚质', element: 'fire', elementLabel: '火', score: 35, prevScore: 38 },
      { code: 'xueyu', name: '血瘀质', element: 'wood', elementLabel: '木', score: 28, prevScore: 25 },
      { code: 'shire', name: '湿热质', element: 'fire', elementLabel: '火', score: 25, prevScore: 30 },
      { code: 'tebing', name: '特禀质', element: 'metal', elementLabel: '金', score: 20, prevScore: 20 },
      { code: 'pinghe', name: '平和质', element: 'metal', elementLabel: '金', score: 55, prevScore: 48 },
    ] as Constitution[],
    careGroups: [
      {
        key: 'diet',
        title: '食疗',
        elementLabel: '土',
        items: [
          { id: 'c1', title: '山药芡实粥', detail: '早餐，补气而不燥', time: '07:30', done: true },
          { id: 'c2', title: '黄芪党参代茶饮', detail: '日内频饮，续至 17:00', time: '09:00', done: true },
          { id: 'c3', title: '忌生冷瓜果', detail: '本周晚餐避开沙拉与冰饮', done: false },
        ],
      },
      {
        key: 'routine',
        title: '起居',
        elementLabel: '金',
        items: [
          { id: 'r1', title: '23:00 前入睡', detail: '子时前入睡养阳气之根', done: false },
          { id: 'r2', title: '午间小憩 20 分钟', detail: '不超过半小时，免扰夜间睡眠', time: '12:40', done: true },
          { id: 'r3', title: '饭后缓行百步', detail: '晚餐后，勿疾走', time: '19:10', done: false },
        ],
      },
      {
        key: 'meridian',
        title: '经络',
        elementLabel: '火',
        items: [
          { id: 'm1', title: '艾灸足三里', detail: '双侧各 15 分钟，距皮肤三指', time: '20:00', done: false },
          { id: 'm2', title: '按揉气海穴', detail: '掌心捂热后顺时针 36 圈', time: '21:00', done: false },
        ],
      },
      {
        key: 'mood',
        title: '情志',
        elementLabel: '木',
        items: [
          { id: 'g1', title: '晨起舒展导引', detail: '八段锦前两式即可', time: '06:50', done: true },
          { id: 'g2', title: '睡前记录三件小事', detail: '写在本子末页即可', time: '22:30', done: false },
        ],
      },
    ] as CareGroup[],
    reminders: [
      { id: 'rem1', title: '随访：调理方案两周复盘', time: '10-18 09:00', channel: '站内 + 短信' },
      { id: 'rem2', title: '舌象复测提醒', time: '10-22 08:00', channel: '站内' },
    ] as Reminder[],
    tongueAspects: [
      { label: '舌色', value: '淡', note: '较上次转润，仍偏淡' },
      { label: '舌形', value: '胖大·有齿痕', note: '齿痕较上次减轻' },
      { label: '苔色', value: '薄白', note: '均匀，根中部略厚' },
      { label: '津液', value: '润', note: '口中不燥' },
    ] as TongueAspect[],
    scoreTrend: {
      dates: ['09-16', '09-23', '09-30', '10-07', '10-14'],
      qixu: [88, 85, 81, 79, 72],
      pinghe: [38, 42, 47, 48, 55],
    },
  }),
  getters: {
    todayItems: (s) => s.careGroups.flatMap((g) => g.items),
    todayDone: (s) => s.careGroups.flatMap((g) => g.items).filter((i) => i.done).length,
    todayTotal: (s) => s.careGroups.flatMap((g) => g.items).length,
  },
})

export function elementColor(key: string): string {
  return ELEMENT_COLOR[key] ?? 'var(--ink)'
}
