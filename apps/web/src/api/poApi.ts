import { apiFetch } from './client';

export type PoStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'APPROVED'
  | 'ISSUED'
  | 'ACKNOWLEDGED'
  | 'PARTIALLY_RECEIVED'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'CLOSED';

export interface PoLineInput {
  categoryId?: string;
  description: string;
  quantity: number;
  unitOfMeasure?: string;
  unitPrice: number;
}

export interface CreatePoFromAwardPayload {
  rfqId: string;
  shippingAddress?: string;
  billingAddress?: string;
  deliveryTerms?: string;
  promisedDeliveryDate?: string;
}

export interface CreateStandalonePoPayload {
  vendorId: string;
  requisitionId?: string;
  currency?: string;
  paymentTerms?: string;
  deliveryTerms?: string;
  shippingAddress?: string;
  billingAddress?: string;
  promisedDeliveryDate?: string;
  taxAmount?: number;
  shippingAmount?: number;
  lines: PoLineInput[];
}

export interface UpdatePoPayload {
  shippingAddress?: string;
  billingAddress?: string;
  deliveryTerms?: string;
  promisedDeliveryDate?: string;
  taxAmount?: number;
  shippingAmount?: number;
  revisionReason?: string;
  lines?: PoLineInput[];
}

export interface PurchaseOrderLine {
  id: string;
  lineNumber: number;
  categoryId?: string;
  description: string;
  quantity: number;
  unitOfMeasure: string;
  unitPrice: number;
  lineTotal: number;
  receivedQuantity: number;
}

export interface PurchaseOrderRevision {
  id: string;
  revisionNumber: number;
  revisionReason?: string;
  createdByName: string;
  createdAt: string;
}

export interface PurchaseOrderDetail {
  id: string;
  orgId: string;
  poNumber: string;
  rfqId?: string;
  rfqNumber?: string;
  quotationId?: string;
  requisitionId?: string;
  vendorId: string;
  vendorName: string;
  vendorTaxId: string;
  vendorContactEmail: string;
  status: PoStatus;
  currency: string;
  subtotal: number;
  taxAmount: number;
  shippingAmount: number;
  totalAmount: number;
  paymentTerms: string;
  deliveryTerms?: string;
  shippingAddress: string;
  billingAddress: string;
  promisedDeliveryDate?: string;
  vendorAcknowledgementRef?: string;
  vendorAcknowledgedAt?: string;
  issuedAt?: string;
  approvedAt?: string;
  cancelledAt?: string;
  cancellationReason?: string;
  revision: number;
  createdAt: string;
  updatedAt: string;
  lines: PurchaseOrderLine[];
  revisions: PurchaseOrderRevision[];
}

export interface PurchaseOrderSummary {
  id: string;
  poNumber: string;
  vendorId: string;
  vendorName: string;
  status: PoStatus;
  currency: string;
  totalAmount: number;
  revision: number;
  issuedAt?: string;
  promisedDeliveryDate?: string;
  createdAt: string;
}

export interface PrintablePoData {
  order: PurchaseOrderDetail;
  organizationName: string;
  organizationTaxId: string;
  renderedHtml: string;
}

export const poApi = {
  list: async (status?: PoStatus): Promise<PurchaseOrderSummary[]> => {
    const params = status ? `?status=${status}` : '';
    return apiFetch<PurchaseOrderSummary[]>(`/api/v1/orders${params}`);
  },

  getById: async (id: string): Promise<PurchaseOrderDetail> => {
    return apiFetch<PurchaseOrderDetail>(`/api/v1/orders/${id}`);
  },

  createFromAward: async (payload: CreatePoFromAwardPayload): Promise<PurchaseOrderDetail> => {
    return apiFetch<PurchaseOrderDetail>('/api/v1/orders/from-award', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  createStandalone: async (payload: CreateStandalonePoPayload): Promise<PurchaseOrderDetail> => {
    return apiFetch<PurchaseOrderDetail>('/api/v1/orders', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  update: async (id: string, payload: UpdatePoPayload): Promise<PurchaseOrderDetail> => {
    return apiFetch<PurchaseOrderDetail>(`/api/v1/orders/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
  },

  approve: async (id: string): Promise<PurchaseOrderDetail> => {
    return apiFetch<PurchaseOrderDetail>(`/api/v1/orders/${id}/approve`, {
      method: 'POST',
    });
  },

  issue: async (id: string): Promise<PurchaseOrderDetail> => {
    return apiFetch<PurchaseOrderDetail>(`/api/v1/orders/${id}/issue`, {
      method: 'POST',
    });
  },

  acknowledge: async (id: string, acknowledgementRef: string, promisedDeliveryDate?: string): Promise<PurchaseOrderDetail> => {
    return apiFetch<PurchaseOrderDetail>(`/api/v1/orders/${id}/acknowledge`, {
      method: 'POST',
      body: JSON.stringify({ acknowledgementRef, promisedDeliveryDate }),
    });
  },

  cancel: async (id: string, reason: string): Promise<PurchaseOrderDetail> => {
    return apiFetch<PurchaseOrderDetail>(`/api/v1/orders/${id}/cancel`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    });
  },

  getPrintable: async (id: string): Promise<PrintablePoData> => {
    return apiFetch<PrintablePoData>(`/api/v1/orders/${id}/print`);
  },
};
