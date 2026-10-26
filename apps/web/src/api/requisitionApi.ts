import { apiFetch } from './client';
import { Requisition } from '../types';

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface RequisitionSearchParams {
  refNumber?: string;
  status?: string;
  departmentId?: string;
  requesterId?: string;
  fromDate?: string;
  toDate?: string;
  minAmount?: number;
  maxAmount?: number;
  page?: number;
  size?: number;
  sort?: string;
}

export const requisitionApi = {
  createDraft: (payload: {
    title: string;
    departmentId: string;
    locationId?: string;
    requiredByDate: string;
    justification: string;
    currency: string;
    lines: Array<{
      lineNumber: number;
      categoryId: string;
      description: string;
      quantity: number;
      uomId: string;
      estimatedUnitPrice: number;
      specifications?: Record<string, any>;
    }>;
  }) =>
    apiFetch<Requisition>('/api/v1/requisitions', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  updateDraft: (id: string, payload: any) =>
    apiFetch<Requisition>(`/api/v1/requisitions/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),

  calculateTotals: (lines: Array<{ lineNumber: number; quantity: number; estimatedUnitPrice: number }>) =>
    apiFetch<{ lineTotals: Array<{ lineNumber: number; lineTotal: number }>; grandTotal: number }>(
      '/api/v1/requisitions/calculate-totals',
      {
        method: 'POST',
        body: JSON.stringify({ lines }),
      }
    ),

  validate: (id: string) =>
    apiFetch<{ valid: boolean; errors: string[]; warnings: string[] }>(
      `/api/v1/requisitions/${id}/validate`,
      { method: 'POST' }
    ),

  submit: (id: string) =>
    apiFetch<Requisition>(`/api/v1/requisitions/${id}/submit`, {
      method: 'POST',
    }),

  returnRequisition: (id: string, comment: string) =>
    apiFetch<Requisition>(`/api/v1/requisitions/${id}/return`, {
      method: 'POST',
      body: JSON.stringify({ comment }),
    }),

  cancelRequisition: (id: string, reason: string) =>
    apiFetch<Requisition>(`/api/v1/requisitions/${id}/cancel`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }),

  getById: (id: string) => apiFetch<Requisition>(`/api/v1/requisitions/${id}`),

  search: (params: RequisitionSearchParams = {}) => {
    const q = new URLSearchParams();
    if (params.refNumber) q.set('refNumber', params.refNumber);
    if (params.status) q.set('status', params.status);
    if (params.departmentId) q.set('departmentId', params.departmentId);
    if (params.requesterId) q.set('requesterId', params.requesterId);
    if (params.fromDate) q.set('fromDate', params.fromDate);
    if (params.toDate) q.set('toDate', params.toDate);
    if (params.minAmount !== undefined) q.set('minAmount', params.minAmount.toString());
    if (params.maxAmount !== undefined) q.set('maxAmount', params.maxAmount.toString());
    if (params.page !== undefined) q.set('page', params.page.toString());
    if (params.size !== undefined) q.set('size', params.size.toString());
    if (params.sort) q.set('sort', params.sort);
    return apiFetch<PageResponse<Requisition>>(`/api/v1/requisitions?${q.toString()}`);
  },
};
