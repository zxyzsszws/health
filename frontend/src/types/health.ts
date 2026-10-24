export type VitalType = 'blood_pressure' | 'blood_sugar' | 'weight' | 'sleep' | 'heart_rate';
export type AbnormalFlag = 'normal' | 'high' | 'low' | 'critical';
export type Decimal = string;

export interface HealthProfileSaveRequest {
  gender?: number | null;
  heightCm?: Decimal | null;
  targetWeightKg?: Decimal | null;
  bloodType?: string | null;
  allergyHistory?: string[];
  chronicDisease?: string[];
  medicalHistory?: string[];
}
export interface HealthProfile extends HealthProfileSaveRequest {
  id: string;
  userId: string;
  status: string;
  currentWeightKg: Decimal | null;
  weightSourceMeasuredAt: string | null;
  age: number | null;
  mainConstitution: string | null;
  mainSyndrome: string | null;
  constitutionSource: string | null;
  constitutionAt: string | null;
  createdAt: string;
  updatedAt: string;
}
export interface VitalCard {
  type: VitalType;
  label: string;
  unit: string;
  value1: Decimal | null;
  value2: Decimal | null;
  displayValue: string | null;
  measuredAt: string | null;
  prevValue1: Decimal | null;
  prevValue2: Decimal | null;
  delta1: Decimal | null;
  delta2: Decimal | null;
  trend: 'up' | 'down' | 'flat' | null;
  abnormalState: 'normal' | 'watch' | 'high' | 'low' | null;
  note: string | null;
  recordCount: number;
}
export interface VitalPoint {
  measuredAt: string;
  day: string;
  value1: Decimal;
  value2: Decimal | null;
}
export interface VitalTrend { type: VitalType; unit: string; days: number; points: VitalPoint[] }
export interface VitalRecord {
  id: string;
  type: VitalType;
  label: string;
  unit: string;
  value1: Decimal;
  value2: Decimal | null;
  displayValue: string;
  measuredAt: string;
  abnormalState: string;
  source: string;
  remark: string | null;
  createdAt: string;
}
export interface VitalRecordCreateRequest {
  type: VitalType;
  value1: Decimal;
  value2?: Decimal | null;
  unit: string;
  measuredAt: string;
  source?: 'manual';
  remark?: string;
}
export interface ExamItemSaveRequest {
  itemName: string;
  shortName: string;
  itemValue: string;
  unit?: string | null;
  refText?: string | null;
  numericValue?: Decimal | null;
  refLow?: Decimal | null;
  refHigh?: Decimal | null;
  abnormalFlag: AbnormalFlag;
  itemGroup?: string | null;
  westernInterpretation?: string | null;
  tcmInterpretation?: string | null;
  sortOrder?: number | null;
}
export interface ExamItem extends ExamItemSaveRequest { id: string }
export interface ExamReportSaveRequest {
  reportNo?: string | null;
  hospital?: string | null;
  reportDate: string;
  summary?: string | null;
  conclusion?: string | null;
  items: ExamItemSaveRequest[];
}
export interface ExamReportCard {
  id: string;
  reportNo: string | null;
  hospital: string | null;
  reportDate: string;
  itemCount: number;
  abnormalCount: number;
  summary: string | null;
  source: string;
  parseStatus: string;
  createdAt: string;
}
export interface ExamReportDetail extends ExamReportCard {
  conclusion: string | null;
  parsedAt: string | null;
  items: ExamItem[];
}
export interface CarePlan {
  id: string;
  title: string;
  constitutionType: string | null;
  syndrome: string | null;
  source: string;
  sourceAnalysisId: string | null;
  status: string;
  validFrom: string | null;
  validTo: string | null;
  summary: string | null;
  adviceGroups: { groupCode: string; groupTitle: string; icon: string; content: string[]; evidence: string | null }[];
  products: {
    productId: string; skuId: string | null; reason: string | null; sortOrder: number | null;
    name: string | null; skuName: string | null; specText: string | null;
    price: Decimal | null; marketPrice: Decimal | null; mainImageFileId: string | null; offShelf: boolean | null;
  }[];
  createdAt: string;
}
