export type ElementKey = 'wood' | 'fire' | 'earth' | 'metal' | 'water'

export interface Constitution {
  code: string
  name: string
  element: ElementKey
  elementLabel: string
  score: number
  prevScore?: number
  dominant?: boolean
}

export interface CareItem {
  id: string
  title: string
  detail: string
  time?: string
  done: boolean
}

export interface CareGroup {
  key: 'diet' | 'routine' | 'meridian' | 'mood'
  title: string
  elementLabel: string
  items: CareItem[]
}

export interface TongueAspect {
  label: string
  value: string
  note: string
}

export interface Reminder {
  id: string
  title: string
  time: string
  channel: string
}
