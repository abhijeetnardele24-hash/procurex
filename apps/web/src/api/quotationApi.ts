import { apiFetch } from './client';

export type QuotationStatus =
  | 'DRAFT'
  | 'SUBMITTED'
  | 'UNDER_EVALUATION'
  | 'AWARDED'
  | 'REJECTED'
  | 'WITHDRAWN';

export interface QuotationLineInput {
  rfqLineId: string;
  unitPrice: number;
  quantity: number;
  leadTimeDays?: number;
  partNumber?: string;
  manufacturer?: string;
  notes?: string;
}

export interface CreateQuotationPayload {
  rfqId: string;
  currency?: string;
  validUntil?: string;
  leadTimeDays?: number;
  paymentTerms?: string;
  warrantyTerms?: string;
  submissionNotes?: string;
  taxAmount?: number;
  shippingAmount?: number;
  lines: QuotationLineInput[];
}

export interface UpdateQuotationPayload {
  validUntil?: string;
  leadTimeDays?: number;
  paymentTerms?: string;
  warrantyTerms?: string;
  submissionNotes?: string;
  taxAmount?: number;
  shippingAmount?: number;
  lines?: QuotationLineInput[];
}

export interface QuotationLine {
  id: string;
  rfqLineId: string;
  rfqLineDescription: string;
  unitPrice?: number | null;
  quantity: number;
  lineTotal?: number | null;
  leadTimeDays?: number;
  partNumber?: string;
  manufacturer?: string;
  notes?: string;
}

export interface QuotationDetail {
  id: string;
  rfqId: string;
  rfqNumber: string;
  rfqTitle: string;
  vendorId: string;
  vendorName: string;
  quotationNumber: string;
  status: QuotationStatus;
  currency: string;
  subtotal?: number | null;
  taxAmount?: number | null;
  shippingAmount?: number | null;
  totalAmount?: number | null;
  validUntil?: string;
  leadTimeDays?: number;
  paymentTerms?: string;
  warrantyTerms?: string;
  submissionNotes?: string;
  withdrawalReason?: string;
  submittedAt?: string;
  withdrawnAt?: string;
  isLate: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
  lines: QuotationLine[];
}

export interface QuotationSummary {
  id: string;
  rfqId: string;
  rfqNumber: string;
  rfqTitle: string;
  vendorId: string;
  vendorName: string;
  quotationNumber: string;
  status: QuotationStatus;
  currency: string;
  totalAmount?: number | null;
  submittedAt?: string;
  isLate: boolean;
  version: number;
}

export const quotationApi = {
  createDraft: async (payload: CreateQuotationPayload): Promise<QuotationDetail> => {
    return apiFetch<QuotationDetail>('/api/v1/quotations', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  updateDraft: async (id: string, payload: UpdateQuotationPayload): Promise<QuotationDetail> => {
    return apiFetch<QuotationDetail>(`/api/v1/quotations/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
  },

  submit: async (id: string): Promise<QuotationDetail> => {
    return apiFetch<QuotationDetail>(`/api/v1/quotations/${id}/submit`, {
      method: 'POST',
    });
  },

  withdraw: async (id: string, reason: string): Promise<QuotationDetail> => {
    return apiFetch<QuotationDetail>(`/api/v1/quotations/${id}/withdraw`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    });
  },

  getById: async (id: string): Promise<QuotationDetail> => {
    return apiFetch<QuotationDetail>(`/api/v1/quotations/${id}`);
  },

  listByRfq: async (rfqId: string): Promise<QuotationSummary[]> => {
    return apiFetch<QuotationSummary[]>(`/api/v1/quotations/rfq/${rfqId}`);
  },

  listMyQuotations: async (): Promise<QuotationSummary[]> => {
    return apiFetch<QuotationSummary[]>('/api/v1/quotations/my');
  },
};
