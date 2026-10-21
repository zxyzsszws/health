import { defineStore } from 'pinia'
import type { CommunityPost } from '@/types/shop'

export const useCommunityStore = defineStore('community', {
  state: () => ({
    topics: [
      { name: '补气日常', count: 128 },
      { name: '三伏贴交流', count: 86 },
      { name: '八段锦打卡', count: 214 },
      { name: '舌象晒图', count: 57 },
      { name: '膏方季', count: 41 },
    ],
    activeTopic: '全部',
    posts: [
      { id: 'a1', title: '坚持黄芪代茶饮第 40 天，下午不再犯困', excerpt: '每天上午泡一次，下午两点那种眼皮沉明显轻了。舌象复测齿痕也浅了一档，把两次报告放一起对比给你们看。', author: '白露不吹空调', constitutionTag: '气虚质', topic: '补气日常', likes: 216, favorites: 88, expertAnswered: true, createdAt: '2026-10-14 21:14' },
      { id: 'a2', title: '艾灸足三里两周，脚凉的改善比预期快', excerpt: '怕冷的先看这条。用的是调理包里的陈艾，每晚 20:00 灸双侧各一刻钟，第十天开始夜里被窝是温的。注意灸后别马上碰凉水。', author: '小满未满', constitutionTag: '阳虚质', topic: '八段锦打卡', likes: 174, favorites: 63, expertAnswered: false, createdAt: '2026-10-14 09:32' },
      { id: 'a3', title: '入秋干咳，麦冬饮配百合粥实测舒服', excerpt: '阴虚的姐妹可以参考：口干咽痒的早上来一碗百合粥，白天喝麦冬枸杞饮。我连喝五天，夜里两点醒的次数从三次减到一次。', author: '阿禾', constitutionTag: '阴虚质', topic: '膏方季', likes: 98, favorites: 41, expertAnswered: true, createdAt: '2026-10-13 18:05' },
      { id: 'a4', title: '八段锦第一式总是耸肩，有同款吗', excerpt: '两手托天理三焦，我一托肩就跟着上跑，脖子酸。求会的朋友指点一下发力顺序，是先到肩还是先到手。', author: '石头不开花', constitutionTag: '气郁质', topic: '八段锦打卡', likes: 45, favorites: 12, expertAnswered: false, createdAt: '2026-10-13 07:50' },
      { id: 'a5', title: '痰湿体质晒舌苔：从厚腻到薄白用了 21 天', excerpt: '每周同一时间、同一盏灯拍舌照，报告里苔厚那栏从 3 档降到 1 档。最大的功臣是戒了晚饭后的甜饮，茯苓茶只是辅助。', author: '青山有雨', constitutionTag: '痰湿质', topic: '舌象晒图', likes: 301, favorites: 156, expertAnswered: true, createdAt: '2026-10-12 22:41' },
    ] as CommunityPost[],
  }),
  getters: {
    filtered: (s) => (s.activeTopic === '全部' ? s.posts : s.posts.filter((p) => p.topic === s.activeTopic)),
  },
})
