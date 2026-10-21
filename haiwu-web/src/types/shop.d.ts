export interface Product {
  id: string
  name: string
  subtitle: string
  glyph: string
  element: 'wood' | 'fire' | 'earth' | 'metal' | 'water'
  price: string
  rating: string
  matchedConstitutions: string[]
  stock: number
  sold: number
}

export interface Kit {
  id: string
  name: string
  constitution: string
  glyph: string
  desc: string
  price: string
  originalPrice: string
  itemCount: number
  productIds: string[]
}

export interface CommunityPost {
  id: string
  title: string
  excerpt: string
  author: string
  constitutionTag: string
  topic: string
  likes: number
  favorites: number
  expertAnswered: boolean
  createdAt: string
}
