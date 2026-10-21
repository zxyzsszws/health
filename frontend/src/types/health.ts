export type VitalType = 'blood_pressure' | 'blood_sugar' | 'weight' | 'sleep' | 'heart_rate';

export interface VitalCard {
  type: VitalType;
  label: string;
  value: string;
  unit: string;
  delta: string;
  trend: 'up' | 'down' | 'flat';
  state: 'normal' | 'watch' | 'high' | 'low';
  note: string;
}

export interface VitalPoint {
  day: string;
  systolic: number;
  diastolic: number;
}

export interface ExamItem {
  name: string;
  short: string;
  value: string;
  unit: string;
  reference: string;
  flag: 'normal' | 'high' | 'low';
  western: string;
  tcm: string;
}

export interface CarePlan {
  constitution: string;
  syndrome: string;
  updatedAt: string;
  groups: { title: string; icon: string; items: string[] }[];
}
