export function yuan(value: number): string {
  const [int, dec] = value.toFixed(2).split('.');
  const trimmed = dec === '00' ? int : `${int}.${dec}`;
  return trimmed.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
}

export function compactCount(value: number): string {
  return value >= 10000 ? `${(value / 10000).toFixed(1)} 万` : value.toLocaleString('zh-CN');
}

export function maskPhone(phone: string): string {
  return `${phone.slice(0, 3)}****${phone.slice(-4)}`;
}
