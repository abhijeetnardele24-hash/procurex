import { apiFetch } from './client';

export interface AdminEntitySummary {
  entity: string;
  label: string;
  totalCount: number;
}

export interface AdminDataRecord {
  id: string;
  code: string;
  title: string;
  subtitle: string;
  status: string;
  createdAt: string;
  metadata: Record<string, string>;
}

export interface AdminDataPageResponse {
  entity: string;
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  content: AdminDataRecord[];
}

export const adminDataApi = {
  getSummary: () =>
    apiFetch<{ entities: AdminEntitySummary[] }>('/api/v1/admin/data/summary'),

  getRecords: (entity: string, q = '', page = 0, size = 20) => {
    const params = new URLSearchParams({
      entity,
      page: String(page),
      size: String(size),
    });
    if (q.trim()) {
      params.set('q', q.trim());
    }
    return apiFetch<AdminDataPageResponse>(`/api/v1/admin/data/records?${params.toString()}`);
  },

  retryOutboxItem: (id: string) =>
    apiFetch<unknown>(`/api/v1/notifications/outbox/${encodeURIComponent(id)}/retry`, {
      method: 'POST',
    }),
};
