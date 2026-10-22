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
