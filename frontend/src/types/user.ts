export type OrderStatus =
  | 'pending_pay'
  | 'pending_ship'
  | 'pending_recv'
  | 'completed'
  | 'closed';

export interface OrderItem {
  id: string;
  name: string;
  image: string;
  imageAlt: string;
  specs: string;
  price: number;
  qty: number;
}

export interface Order {
  id: string;
  createdAt: string;
  status: OrderStatus;
  shopId: string;
  shopName: string;
  items: OrderItem[];
  goodsTotal: number;
  discount: number;
  freight: number;
  payTotal: number;
  payMethod: string;
  addressSummary: string;
  remark?: string;
  invoice?: string;
  express?: {
    company: string;
    no: string;
    state: string;
    eta: string;
    tracks: { time: string; label: string }[];
  };
  timeline: { label: string; time: string; done: boolean }[];
}

export interface Address {
  id: string;
  name: string;
  phone: string;
  region: string;
  detail: string;
  tag: string;
  isDefault: boolean;
}

export interface Coupon {
  id: string;
  title: string;
  line: string;
  threshold: number;
  value: number;
  scope: string;
  expires: string;
  state: 'unused' | 'used' | 'expired';
}
