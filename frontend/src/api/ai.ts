import { http } from '@/api/http';
import type { PageResult, SysConfigPublic } from '@/types/api';
import type { AnalysisExecution, Questionnaire, TongueAnalysis, TongueRecord } from '@/types/ai';

const RECORD = '/v1/ai/tongue-record';
const ANALYSIS = '/v1/ai/tongue-analysis';

export function getLatestAnalysis(): Promise<TongueAnalysis | null> {
  return http.get<TongueAnalysis | null>(`${ANALYSIS}/latest`);
}

export function getAnalysis(id: string): Promise<TongueAnalysis> {
  return http.get<TongueAnalysis>(`${ANALYSIS}/${id}`);
}

export function listTongueRecords(page = 1, pageSize = 20): Promise<PageResult<TongueRecord>> {
  return http.get<PageResult<TongueRecord>>(RECORD, { params: { page, pageSize } });
}

export function getTongueRecord(id: string): Promise<TongueRecord> {
  return http.get<TongueRecord>(`${RECORD}/${id}`);
}

export function createTongueRecord(captureSource: 'camera' | 'upload'): Promise<Pick<TongueRecord, 'id' | 'status' | 'progress' | 'captureTime'>> {
  return http.post(RECORD, { captureSource });
}

export function executeAnalysis(recordId: string, questionnaireVersion: string, answers: { code: string; score: number }[]): Promise<AnalysisExecution> {
  return http.post( `${ANALYSIS}/execute`, { recordId, questionnaireVersion, answers });
}

export async function getQuestionnaire(): Promise<Questionnaire> {
  const config = await http.get<SysConfigPublic>('/v1/user/sys-config/public');
  const value = config.constitutionQuestionnaire as Partial<Questionnaire> | null;
  if (!value || typeof value.version !== 'string' || typeof value.title !== 'string'
    || !value.scale || !Number.isInteger(value.scale.min) || !Number.isInteger(value.scale.max)
    || value.scale.max < value.scale.min || !Array.isArray(value.scale.labels)
    || !Array.isArray(value.items) || !value.items.length
    || !value.items.every((item) => typeof item.code === 'string' && typeof item.text === 'string')) {
    throw new Error('问卷配置不可用，请稍后重试');
  }
  return value as Questionnaire;
}

export const captureSteps = [
  '舌体自然伸出，舌尖轻抵下唇',
  '舌面朝向镜头，避免反光',
  '背景使用纯白或浅灰',
  '张口幅度以能拍全舌面为准',
];
