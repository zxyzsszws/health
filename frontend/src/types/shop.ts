export interface Product {
  id: string;
  name: string;
  subtitle: string;
  category: string;
  brand: string;
  /** §4.2.1 商品卡片直接带店铺主键；mock 阶段可能缺省 */
  shopId?: string;
  price: number;
  listPrice?: number;
  stock: number;
  sold: number;
  rating: number;
  tags: string[];
  image: string;
  imageAlt: string;
  tall?: boolean;
}

export interface CategoryNode {
  id: string;
  name: string;
  icon: string;
  children: { name: string; hot?: boolean }[];
}

export interface Banner {
  id: string;
  title: string;
  body: string;
  action: string;
  image: string;
  imageAlt: string;
}

export interface CartLine {
  product: Product;
  qty: number;
  specs: string;
  selected: boolean;
}

export interface SkuValue {
  name: string;
  priceDelta?: number;
  stock?: number;
}

export interface SkuGroup {
  name: string;
  hint?: string;
  values: SkuValue[];
}

export interface Review {
  id: string;
  author: { name: string; initials: string; tag: string };
  rating: number;
  date: string;
  specs: string;
  content: string;
  reply?: string;
  likes: number;
  media?: { src: string; alt: string }[];
}

export interface ProductDetailInfo extends Product {
  gallery: { src: string; alt: string }[];
  skuGroups: SkuGroup[];
  attributes: { label: string; value: string }[];
  services: { icon: string; title: string; line: string }[];
  highlights: { title: string; body: string }[];
  sections: { title: string; paras: string[] }[];
  shopId: string;
  positiveRate: number;
  reviewCount: number;
  reviewTags: { name: string; count: number; sentiment: 'pos' | 'neg' }[];
  matching: { constitution: string; line: string; score: number }[];
}

export interface BrandShop {
  id: string;
  name: string;
  display: string;
  tag: string;
  tagline: string;
  place: string;
  since: string;
  followers: number;
  positiveRate: number;
  shipHours: number;
  image: string;
  imageAlt: string;
  qualifications: { label: string; value: string }[];
  notices: string[];
}
