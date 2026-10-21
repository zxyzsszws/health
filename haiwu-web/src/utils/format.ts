import dayjs from 'dayjs'

export function formatDateTime(v: string): string {
  return dayjs(v).format('YYYY年M月D日 HH:mm')
}

export function formatDate(v: string): string {
  return dayjs(v).format('YYYY-MM-DD')
}

export function relativeTime(v: string): string {
  const now = dayjs()
  const t = dayjs(v)
  const diffMin = now.diff(t, 'minute')
  if (diffMin < 1) return '刚刚'
  if (diffMin < 60) return `${diffMin} 分钟前`
  if (now.diff(t, 'hour') < 24) return `${now.diff(t, 'hour')} 小时前`
  if (now.diff(t, 'day') < 7) return `${now.diff(t, 'day')} 天前`
  return t.format('M月D日')
}

export function yuan(v: string | number): string {
  return `¥${Number(v).toFixed(2)}`
}
