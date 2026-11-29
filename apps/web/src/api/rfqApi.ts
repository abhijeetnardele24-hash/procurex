import { apiFetch } from './client';

export type RfqStatus =
  | 'DRAFT'
  | 'SCHEDULED'
  | 'OPEN'
  | 'CLOSED'
  | 'CANCELLED'
  | 'EVALUATING'
  | 'AWARDED'
  | 'NO_AWARD';

export interface RfqSummary {
  id: string;
  rfqNumber: string;
  title: string;
  currency: string;
  status: RfqStatus;
  issueDate?: string;
  responseDeadline: string;
  version: number;
  lineCount: number;
  invitedVendorCount: number;
  createdAt: string;
}

export interface RfqLine {
  id: string;
  lineNumber: number;
  categoryId?: string;
  description: string;
  quantity: number;
  unitOfMeasure: string;
  targetUnitPrice?: number;
  specifications?: string;
}

export interface RfqInvitation {
  id: string;
  vendorId: string;
  vendorName: string;
  status: string;
  invitedAt: string;
}

export interface RfqDetail {
  id: string;
  orgId: string;
  requisitionId?: string;
  rfqNumber: string;
  title: string;
  description?: string;
  currency: string;
  status: RfqStatus;
  issueDate?: string;
  responseDeadline: string;
  deliveryRequirements?: string;
  commercialTerms?: string;
  contactName?: string;
  contactEmail?: string;
  version: number;
  createdBy: string;
  createdAt: string;
  updatedAt: string;
  lines: RfqLine[];
  invitations?: RfqInvitation[];
}

export interface RfqClarification {
  id: string;
  rfqId: string;
  senderId: string;
  vendorId?: string;
  subject: string;
  message: string;
  isBroadcast: boolean;
  createdAt: string;
}

export interface CreateRfqPayload {
  title: string;
  description?: string;
  responseDeadline: string;
  currency?: string;
  deliveryRequirements?: string;
  commercialTerms?: string;
  contactName?: string;
  contactEmail?: string;
  lines: {
    description: string;
    quantity: number;
    unitOfMeasure: string;
    categoryId?: string;
    targetUnitPrice?: number;
    specifications?: string;
  }[];
  initialVendorIds?: string[];
}

export const rfqApi = {
  list: async (status?: RfqStatus, page = 0, size = 20): Promise<{ content: RfqSummary[]; totalElements: number }> => {
    const params = new URLSearchParams({ page: page.toString(), size: size.toString() });
    if (status) params.append('status', status);
    return apiFetch<{ content: RfqSummary[]; totalElements: number }>(`/api/v1/rfqs?${params.toString()}`);
  },

  getById: async (id: string): Promise<RfqDetail> => {
    return apiFetch<RfqDetail>(`/api/v1/rfqs/${id}`);
  },

  create: async (payload: CreateRfqPayload): Promise<RfqDetail> => {
    return apiFetch<RfqDetail>('/api/v1/rfqs', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  createFromRequisition: async (payload: { requisitionId: string; title: string; responseDeadline: string; deliveryRequirements?: string; commercialTerms?: string; initialVendorIds?: string[] }): Promise<RfqDetail> => {
    return apiFetch<RfqDetail>('/api/v1/rfqs/from-requisition', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  inviteVendors: async (id: string, vendorIds: string[]): Promise<RfqDetail> => {
    return apiFetch<RfqDetail>(`/api/v1/rfqs/${id}/invitations`, {
      method: 'POST',
      body: JSON.stringify({ vendorIds }),
    });
  },

  publish: async (id: string): Promise<RfqDetail> => {
    return apiFetch<RfqDetail>(`/api/v1/rfqs/${id}/publish`, {
      method: 'POST',
    });
  },

  updateStatus: async (id: string, status: RfqStatus, reason?: string): Promise<RfqDetail> => {
    return apiFetch<RfqDetail>(`/api/v1/rfqs/${id}/status`, {
      method: 'PUT',
      body: JSON.stringify({ status, reason }),
    });
  },

  unsealBids: async (id: string): Promise<RfqDetail> => {
    return apiFetch<RfqDetail>(`/api/v1/rfqs/${id}/unseal-bids`, {
      method: 'POST',
    });
  },

  extendDeadline: async (id: string, newDeadline: string, reason: string): Promise<RfqDetail> => {
    return apiFetch<RfqDetail>(`/api/v1/rfqs/${id}/extend-deadline`, {
      method: 'POST',
      body: JSON.stringify({ newDeadline, reason }),
    });
  },

  addClarification: async (id: string, subject: string, message: string, isBroadcast: boolean, vendorId?: string): Promise<RfqClarification> => {
    return apiFetch<RfqClarification>(`/api/v1/rfqs/${id}/clarifications`, {
      method: 'POST',
      body: JSON.stringify({ subject, message, isBroadcast, vendorId }),
    });
  },

  getClarifications: async (id: string): Promise<RfqClarification[]> => {
    return apiFetch<RfqClarification[]>(`/api/v1/rfqs/${id}/clarifications`);
  },

  listVendorRfqs: async (): Promise<RfqSummary[]> => {
    return apiFetch<RfqSummary[]>('/api/v1/rfqs/vendor/me');
  },
};
