import { apiFetch } from './client';
import { Vendor, VendorComplianceDoc } from '../types';

export const vendorApi = {
  listVendors: (status?: string) =>
    apiFetch<Vendor[]>(status ? `/api/v1/vendors?status=${encodeURIComponent(status)}` : '/api/v1/vendors'),

  getVendor: (id: string) => apiFetch<Vendor>(`/api/v1/vendors/${id}`),

  inviteVendor: (legalName: string, contactEmail: string) =>
    apiFetch<{ invitationId: string; token: string }>('/api/v1/vendors/invitations', {
      method: 'POST',
      body: JSON.stringify({ legalName, contactEmail }),
    }),

  verifyInvitationToken: (token: string) =>
    apiFetch<{ valid: boolean; email: string; legalName: string }>(`/api/v1/vendors/invitations/verify?token=${token}`),

  registerVendor: (payload: {
    token: string;
    legalName: string;
    tradeName?: string;
    taxId: string;
    businessStructure: string;
    contactPhone?: string;
    currency: string;
    paymentTerms: string;
    bankName: string;
    routingNumber: string;
    accountNumber: string;
    accountHolderName: string;
  }) =>
    apiFetch<Vendor>('/api/v1/vendors/register', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  updateStatus: (id: string, status: 'ACTIVE' | 'SUSPENDED', reason?: string) =>
    apiFetch<Vendor>(`/api/v1/vendors/${id}/status`, {
      method: 'PUT',
      body: JSON.stringify({ status, reason }),
    }),

  listComplianceDocs: (vendorId: string) =>
    apiFetch<VendorComplianceDoc[]>(`/api/v1/vendors/${vendorId}/compliance`),

  verifyComplianceDoc: (vendorId: string, docId: string, status: 'VERIFIED' | 'REJECTED') =>
    apiFetch<VendorComplianceDoc>(`/api/v1/vendors/${vendorId}/compliance/${docId}/verify`, {
      method: 'PUT',
      body: JSON.stringify({ status }),
    }),

  getBankDetails: (vendorId: string) =>
    apiFetch<{ bankName: string; routingNumber: string; accountNumber: string; accountHolderName: string }>(
      `/api/v1/vendors/${vendorId}/bank-details`
    ),

  updateBankDetails: (
    vendorId: string,
    details: { bankName: string; routingNumber: string; accountNumber: string; accountHolderName: string }
  ) =>
    apiFetch<void>(`/api/v1/vendors/${vendorId}/bank-details`, {
      method: 'PUT',
      body: JSON.stringify(details),
    }),
};
