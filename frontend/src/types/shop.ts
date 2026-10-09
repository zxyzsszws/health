export interface Product {
  id: string;
  name: string;
  subtitle: string;
  category: string;
  brand: string;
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
}
