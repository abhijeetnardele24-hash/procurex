import { apiFetch } from './client';
import { ApprovalTimeline, PendingApprovalTask, ApprovalRule, ApprovalStep } from '../types';

export const approvalApi = {
  getPendingTasks: () => apiFetch<PendingApprovalTask[]>('/api/v1/approval-tasks/pending'),

  getOverdueTasks: () => apiFetch<PendingApprovalTask[]>('/api/v1/approval-tasks/overdue'),

  recordDecision: (taskId: string, decision: 'APPROVE' | 'REJECT' | 'RETURN', comment?: string, onBehalfOfId?: string) =>
    apiFetch<ApprovalStep>(`/api/v1/approval-tasks/${taskId}/decision`, {
      method: 'POST',
      body: JSON.stringify({ decision, comment, onBehalfOfId }),
    }),

  getTimeline: (requisitionId: string) =>
    apiFetch<ApprovalTimeline>(`/api/v1/approvals/requisitions/${requisitionId}/timeline`),

  listRules: () => apiFetch<ApprovalRule[]>('/api/v1/approval-rules'),

  createRule: (rule: Partial<ApprovalRule>) =>
    apiFetch<ApprovalRule>('/api/v1/approval-rules', {
      method: 'POST',
      body: JSON.stringify(rule),
    }),

  updateRuleStatus: (id: string, status: 'ACTIVE' | 'INACTIVE') =>
    apiFetch<ApprovalRule>(`/api/v1/approval-rules/${id}/status`, {
      method: 'PUT',
      body: JSON.stringify({ status }),
    }),
};
