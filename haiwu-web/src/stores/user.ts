import { defineStore } from 'pinia'

export const useUserStore = defineStore('user', {
  state: () => ({
    loggedIn: true,
    name: '沈昭',
    level: '银卡',
    points: 2380,
    growth: 1860,
    nextLevelGrowth: 6000,
    streakDays: 128,
    checkinWeek: [true, true, true, false, true, true, false],
    addresses: [
      { id: 'ad1', name: '沈昭', phone: '138****6620', detail: '浙江省杭州市西湖区文三路 189 号 海屋大厦 7F', isDefault: true },
    ],
    orders: [
      { id: 'o1', orderNo: 'HW202610080912000123', title: '气虚两周调养包', amount: '229.00', status: '待收货', date: '2026-10-08' },
      { id: 'o2', orderNo: 'HW202609302001000077', title: '艾叶温阳足浴包 ×2', amount: '119.80', status: '已完成', date: '2026-09-30' },
    ],
    favorites: ['p3', 'p5'],
  }),
  getters: {
    growthPercent: (s) => Math.round((s.growth / s.nextLevelGrowth) * 10),
  },
})
