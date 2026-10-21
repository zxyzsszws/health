import { defineStore } from 'pinia'
import type { Kit, Product } from '@/types/shop'

export const useShopStore = defineStore('shop', {
  state: () => ({
    constitutionTabs: ['气虚质', '阳虚质', '阴虚质', '痰湿质', '气郁质', '血瘀质', '湿热质', '特禀质', '平和质'],
    activeTab: '气虚质',
    products: [
      { id: 'p1', name: '怀山芡实粉', subtitle: '蒸制铁棍怀山 · 配芡实', glyph: '山', element: 'earth', price: '89.00', rating: '4.80', matchedConstitutions: ['气虚质', '痰湿质'], stock: 86, sold: 1240 },
      { id: 'p2', name: '黄芪党参切片', subtitle: '陇西黄芪 · 潞党参', glyph: '芪', element: 'earth', price: '126.00', rating: '4.90', matchedConstitutions: ['气虚质'], stock: 42, sold: 856 },
      { id: 'p3', name: '艾叶温阳足浴包', subtitle: '五年陈艾 · 配桂枝花椒', glyph: '艾', element: 'water', price: '59.90', rating: '4.70', matchedConstitutions: ['阳虚质', '气虚质'], stock: 130, sold: 2310 },
      { id: 'p4', name: '玫瑰佛手舒郁茶', subtitle: '平阴玫瑰 · 金华佛手', glyph: '花', element: 'wood', price: '72.00', rating: '4.60', matchedConstitutions: ['气郁质', '血瘀质'], stock: 64, sold: 512 },
      { id: 'p5', name: '麦冬枸杞饮', subtitle: '涪城麦冬 · 宁夏枸杞', glyph: '冬', element: 'fire', price: '98.00', rating: '4.80', matchedConstitutions: ['阴虚质', '湿热质'], stock: 55, sold: 733 },
      { id: 'p6', name: '茯苓陈皮茶', subtitle: '云苓 · 新会三年皮', glyph: '苓', element: 'earth', price: '66.00', rating: '4.50', matchedConstitutions: ['痰湿质'], stock: 78, sold: 401 },
      { id: 'p7', name: '桂枝生姜红枣汤料', subtitle: '三样配齐 · 每袋一次的量', glyph: '姜', element: 'water', price: '45.00', rating: '4.70', matchedConstitutions: ['阳虚质', '特禀质'], stock: 96, sold: 688 },
      { id: 'p8', name: '藿香清凉饮', subtitle: '广藿香 · 紫苏 · 甘草', glyph: '藿', element: 'metal', price: '52.00', rating: '4.40', matchedConstitutions: ['湿热质'], stock: 110, sold: 297 },
    ] as Product[],
    kits: [
      { id: 'k1', name: '气虚两周调养包', constitution: '气虚质', glyph: '筹', desc: '含怀山芡实粉、黄芪党参切片、艾叶足浴包，配两周食疗单', price: '229.00', originalPrice: '274.90', itemCount: 3, productIds: ['p1', 'p2', 'p3'] },
      { id: 'k2', name: '阳虚过冬暖身包', constitution: '阳虚质', glyph: '暖', desc: '足浴包 + 桂枝姜枣汤料 + 穴位图卡，寒潮前备好', price: '119.00', originalPrice: '144.90', itemCount: 3, productIds: ['p3', 'p7'] },
    ] as Kit[],
    cartCount: 2,
  }),
  getters: {
    byConstitution: (s) => (c: string) => s.products.filter((p) => p.matchedConstitutions.includes(c)),
    detail: (s) => (id: string) => s.products.find((p) => p.id === id),
    kitDetail: (s) => (id: string) => s.kits.find((k) => k.id === id),
  },
})
