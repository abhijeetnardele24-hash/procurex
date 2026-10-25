import { apiFetch } from './client';
import { AuditEvent } from '../types';
import { PageResponse } from './requisitionApi';

export const auditApi = {
  searchEvents: (params: {
    eventType?: string;
    targetType?: string;
    targetId?: string;
    fromTime?: string;
    toTime?: string;
    page?: number;
    size?: number;
  }) => {
    const q = new URLSearchParams();
    if (params.eventType) q.set('eventType', params.eventType);
    if (params.targetType) q.set('targetType', params.targetType);
    if (params.targetId) q.set('targetId', params.targetId);
    if (params.fromTime) q.set('fromTime', params.fromTime);
    if (params.toTime) q.set('toTime', params.toTime);
    if (params.page !== undefined) q.set('page', params.page.toString());
    if (params.size !== undefined) q.set('size', params.size.toString());
    return apiFetch<PageResponse<AuditEvent>>(`/api/v1/audit/events?${q.toString()}`);
  },
};
