import { apiFetch } from './client';

export type DiscrepancyType =
  | 'DAMAGED'
  | 'DEFECTIVE'
  | 'SHORT_SHIPMENT'
  | 'INCORRECT_SPECIFICATION'
  | 'OTHER';

export interface ReceiptLineInput {
  poLineId: string;
  acceptedQuantity: number;
  rejectedQuantity?: number;
  notes?: string;
}

export interface ReceiptDiscrepancyInput {
  poLineId: string;
  discrepancyType: DiscrepancyType;
  discrepantQuantity: number;
  description: string;
}

export interface CreateReceiptPayload {
  poId: string;
  deliveryNoteNumber?: string;
  carrierName?: string;
  trackingNumber?: string;
  receivedAt?: string;
  notes?: string;
  lines: ReceiptLineInput[];
  discrepancies?: ReceiptDiscrepancyInput[];
}

export interface ReceiptLine {
  id: string;
  poLineId: string;
  itemDescription: string;
  acceptedQuantity: number;
  rejectedQuantity: number;
  notes?: string;
}

export interface ReceiptDiscrepancy {
  id: string;
  poLineId: string;
  itemDescription: string;
  discrepancyType: DiscrepancyType;
  discrepantQuantity: number;
  description: string;
  vendorNotified: boolean;
  createdAt: string;
}

export interface ReceiptDetail {
  id: string;
  orgId: string;
  receiptNumber: string;
  poId: string;
  poNumber: string;
  vendorName: string;
  deliveryNoteNumber?: string;
  carrierName?: string;
  trackingNumber?: string;
  receivedAt: string;
  receivedByName: string;
  notes?: string;
  createdAt: string;
  lines: ReceiptLine[];
  discrepancies: ReceiptDiscrepancy[];
}

export interface ReceiptSummary {
  id: string;
  receiptNumber: string;
  poId: string;
  poNumber: string;
  vendorName: string;
  deliveryNoteNumber?: string;
  receivedAt: string;
  lineCount: number;
  discrepancyCount: number;
}

export const receiptApi = {
  create: async (payload: CreateReceiptPayload): Promise<ReceiptDetail> => {
    return apiFetch<ReceiptDetail>('/api/v1/receipts', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  getById: async (id: string): Promise<ReceiptDetail> => {
    return apiFetch<ReceiptDetail>(`/api/v1/receipts/${id}`);
  },

  listByPo: async (poId: string): Promise<ReceiptSummary[]> => {
    return apiFetch<ReceiptSummary[]>(`/api/v1/receipts/po/${poId}`);
  },

  shortClosePo: async (poId: string, reason: string): Promise<void> => {
    return apiFetch<void>(`/api/v1/orders/${poId}/short-close`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    });
  },
};
