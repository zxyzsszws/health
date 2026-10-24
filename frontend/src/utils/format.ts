/** 金额展示：入参可能是 `undefined`（字段尚未加载），一律回落成 `0.00` 的写法。 */
export function yuan(value: number | string | null | undefined): string {
  const n = typeof value === 'number' ? value : Number(value ?? 0);
  if (!Number.isFinite(n)) return '0';
  const [int, dec] = n.toFixed(2).split('.');
  const trimmed = dec === '00' ? int : `${int}.${dec}`;
  return trimmed.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
}

export function compactCount(value: number): string {
  return value >= 10000 ? `${(value / 10000).toFixed(1)} 万` : value.toLocaleString('zh-CN');
}

export function maskPhone(phone: string): string {
  return `${phone.slice(0, 3)}****${phone.slice(-4)}`;
}

/** 服务端金额是字符串（§1.4 `BigDecimal → toPlainString`），参与运算前统一转数字。 */
export function num(value: string | number | null | undefined): number {
  if (value === null || value === undefined || value === '') return 0;
  const n = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(n) ? n : 0;
}

/**
 * `LocalDateTime` 序列化成 ISO 字符串（`2026-10-24T09:30:00`），展示时去掉 `T`
 * 并截到分钟。空值回落到 `—`，不要让模板里出现 `null`。
 */
export function dateTime(value: string | null | undefined): string {
  if (!value) return '—';
  const text = value.replace('T', ' ');
  return text.length > 16 ? text.slice(0, 16) : text;
}
