export interface ConstitutionScore {
  name: string;
  score: number;
}

export interface TongueAnalysis {
  tongueColor: string;
  tongueShape: string;
  coatingColor: string;
  coatingThickness: string;
  toothMark: string;
  sublingualVein: string;
  syndrome: string;
  confidence: number;
  scores: ConstitutionScore[];
  summary: string;
  capturedAt: string;
  device: string;
  light: string;
}
