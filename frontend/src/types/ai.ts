export interface ConstitutionScore {
  name: string;
  score: number;
  rank: number;
}

export interface TongueAnalysis {
  id: string;
  tongueRecordId: string;
  primaryConstitution: string;
  secondaryConstitution: string | null;
  constitutionScores: ConstitutionScore[];
  tongueColor: string | null;
  tongueShape: string | null;
  coatingColor: string | null;
  coatingThickness: string | null;
  toothMark: string | null;
  sublingualVein: string | null;
  features: string[];
  causes: { cause: string; evidence: string }[];
  syndrome: string;
  confidence: string | null;
  summary: string;
  suggestion: string;
  engineCode: string;
  engineVersion: string;
  analyzedAt: string;
}

export interface TongueRecord {
  id: string;
  userId: string;
  healthProfileId: string;
  imageFileId: string;
  sublingualFileId: string | null;
  captureSource: string;
  captureTime: string;
  deviceInfo: string | null;
  environment: { device: string | null; light: string | null; distance: string | null } | null;
  status: 'pending' | 'analyzing' | 'analyzed' | 'failed';
  progress: number;
  failReasonCode: string | null;
  failReason: string | null;
  retryCount: number;
  analysisDurationMs: number | null;
  analysisId: string | null;
  createdAt: string;
}

export interface Questionnaire {
  version: string;
  title: string;
  scale: { min: number; max: number; labels: string[] };
  items: { code: string; constitution: string; text: string; reversed: boolean }[];
  constitutionOrder: string[];
}

export interface AnalysisExecution {
  recordId: string;
  status: string;
  progress: number;
  pollAfterMs: number;
}
