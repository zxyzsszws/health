import { http } from './http';
import type { PageResult } from '@/types/api';
import type {
  CarePlan, ExamReportCard, ExamReportDetail, ExamReportSaveRequest, HealthProfile,
  HealthProfileSaveRequest, VitalCard, VitalRecord, VitalRecordCreateRequest, VitalTrend, VitalType,
} from '@/types/health';

const root = '/v1/health';
const profilePath = `${root}/health-profile`;
const vitalPath = `${root}/vital-sign-record`;
const reportPath = `${root}/physical-exam-report`;
export const getHealthProfile = () => http.get<HealthProfile | null>(`${profilePath}/me`);
export const createHealthProfile = (body: HealthProfileSaveRequest) => http.post<HealthProfile>(profilePath, body);
export const updateHealthProfile = (body: HealthProfileSaveRequest) => http.put<HealthProfile>(`${profilePath}/me`, body);
export const getVitalCards = () => http.get<{ records: VitalCard[] }>(`${vitalPath}/cards`);
export const getVitalTrend = (type: VitalType, days = 14) => http.get<VitalTrend>(`${vitalPath}/trend`, { params: { type, days } });
export const getVitalRecords = (params: { type?: VitalType; startDate?: string; endDate?: string; page?: number; pageSize?: number } = {}) => http.get<PageResult<VitalRecord>>(vitalPath, { params });
export const createVitalRecord = (body: VitalRecordCreateRequest) => http.post<VitalRecord>(vitalPath, body);
export const createVitalRecords = (records: VitalRecordCreateRequest[]) => http.post<{ created: number }>(`${vitalPath}/batch`, { records });
export const deleteVitalRecord = (id: string) => http.delete<void>(`${vitalPath}/${encodeURIComponent(id)}`);
export const getExamReports = (page = 1, pageSize = 10) => http.get<PageResult<ExamReportCard>>(reportPath, { params: { page, pageSize } });
export const getExamReport = (id: string) => http.get<ExamReportDetail>(`${reportPath}/${encodeURIComponent(id)}`);
export const createExamReport = (body: ExamReportSaveRequest) => http.post<ExamReportDetail>(reportPath, body);
export const updateExamReport = (id: string, body: ExamReportSaveRequest) => http.put<ExamReportDetail>(`${reportPath}/${encodeURIComponent(id)}`, body);
export const deleteExamReport = (id: string) => http.delete<void>(`${reportPath}/${encodeURIComponent(id)}`);
export const getActiveCarePlan = () => http.get<CarePlan | null>(`${root}/care-plan/active`);
export const getCarePlans = (page = 1, pageSize = 10) => http.get<PageResult<CarePlan>>(`${root}/care-plan`, { params: { page, pageSize } });
export const getCarePlan = (id: string) => http.get<CarePlan>(`${root}/care-plan/${encodeURIComponent(id)}`);
