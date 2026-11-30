import { apiFetch } from './client';
import { Vendor, VendorComplianceDoc } from '../types';

export interface VendorSelfProfile {
  id: string;
  organizationId: string;
  vendorCode: string;
  name: string;
  legalName: string;
  taxId: string;
  registrationNumber?: string;
  businessType?: string;
  primaryContactName: string;
  primaryContactEmail: string;
  primaryContactPhone?: string;
  addressLine1?: string;
  addressLine2?: string;
  city?: string;
  state?: string;
  postalCode?: string;
  country?: string;
  paymentTermsDays: number;
  status: string;
  statusReason?: string;
  createdAt: string;
  updatedAt: string;
  bankDetails?: {
    id: string;
    vendorId: string;
    bankName: string;
    accountNumberMask: string;
    routingCode: string;
    branchName?: string;
    accountType?: string;
  } | null;
  documents: VendorComplianceDoc[];
}

export interface UpdateMyVendorProfilePayload {
  primaryContactName: string;
  primaryContactEmail: string;
  primaryContactPhone?: string;
  addressLine1?: string;
  addressLine2?: string;
  city?: string;
  state?: string;
  postalCode?: string;
  country?: string;
}

function mapVendorSelfProfile(res: Omit<VendorSelfProfile, 'documents'> & {
  documents?: Array<{
    id: string;
    vendorId: string;
    documentType: string;
    fileName?: string;
    documentName?: string;
    issueDate?: string;
    issuedDate?: string;
    expirationDate?: string;
    expiryDate?: string;
    verificationStatus: 'PENDING' | 'VERIFIED' | 'REJECTED';
    expired?: boolean;
    isExpired?: boolean;
    createdAt: string;
  }>;
}): VendorSelfProfile {
  return {
    ...res,
    documents: (res.documents ?? []).map((d) => ({
      id: d.id,
      vendorId: d.vendorId,
      documentType: d.documentType,
      documentName: d.fileName ?? d.documentName ?? 'Compliance Document',
      issuedDate: d.issueDate ?? d.issuedDate,
      expiryDate: d.expirationDate ?? d.expiryDate,
      verificationStatus: d.verificationStatus,
      isExpired: Boolean(d.expired ?? d.isExpired),
      createdAt: d.createdAt,
    })),
  };
}

export const vendorApi = {
  listVendors: (status?: string) =>
    apiFetch<Vendor[]>(status ? `/api/v1/vendors?status=${encodeURIComponent(status)}` : '/api/v1/vendors'),

  getVendor: (id: string) => apiFetch<Vendor>(`/api/v1/vendors/${id}`),

  getMyProfile: async (): Promise<VendorSelfProfile> => {
    const res = await apiFetch<VendorSelfProfile>('/api/v1/vendors/me');
    return mapVendorSelfProfile(res);
  },

  updateMyProfile: async (payload: UpdateMyVendorProfilePayload): Promise<VendorSelfProfile> => {
    const res = await apiFetch<VendorSelfProfile>('/api/v1/vendors/me', {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
    return mapVendorSelfProfile(res);
  },

  inviteVendor: async (legalName: string, contactEmail: string) => {
    const res = await apiFetch<{ invitation?: { id: string }; invitationToken?: string; invitationId?: string; token?: string; status?: string }>(
      '/api/v1/vendors/invite',
      {
        method: 'POST',
        body: JSON.stringify({ email: contactEmail, companyName: legalName }),
      }
    );
    return {
      invitationId: res.invitation?.id ?? res.invitationId ?? '',
      status: res.status ?? 'QUEUED',
      token: res.invitationToken ?? res.token,
    };
  },

  verifyInvitationToken: async (token: string) => {
    const res = await apiFetch<{
      valid?: boolean;
      status?: string;
      email: string;
      companyName?: string;
      legalName?: string;
    }>(`/api/v1/vendors/invitations/verify?token=${encodeURIComponent(token)}`);
    return {
      valid: res.valid ?? res.status === 'PENDING',
      email: res.email,
      legalName: res.companyName ?? res.legalName ?? '',
    };
  },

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
      method: 'POST',
      body: JSON.stringify({
        targetStatus: status,
        comment: reason?.trim() || `Status updated to ${status}`,
      }),
    }),

  listComplianceDocs: async (vendorId: string): Promise<VendorComplianceDoc[]> => {
    const detail = await apiFetch<Vendor & { documents?: Array<{
      id: string;
      vendorId: string;
      documentType: string;
      fileName: string;
      issueDate?: string;
      expirationDate?: string;
      verificationStatus: 'PENDING' | 'VERIFIED' | 'REJECTED';
      expired?: boolean;
      createdAt: string;
    }> }>(`/api/v1/vendors/${vendorId}`);
    return (detail.documents ?? []).map((d) => ({
      id: d.id,
      vendorId: d.vendorId,
      documentType: d.documentType,
      documentName: d.fileName,
      issuedDate: d.issueDate,
      expiryDate: d.expirationDate,
      verificationStatus: d.verificationStatus,
      isExpired: Boolean(d.expired),
      createdAt: d.createdAt,
    }));
  },

  verifyComplianceDoc: (vendorId: string, docId: string, status: 'VERIFIED' | 'REJECTED') =>
    apiFetch<VendorComplianceDoc>(`/api/v1/vendors/${vendorId}/documents/${docId}/verify`, {
      method: 'POST',
      body: JSON.stringify({ verificationStatus: status }),
    }),

  getBankDetails: async (vendorId: string) => {
    const res = await apiFetch<{
      bankName: string;
      routingCode?: string;
      routingNumber?: string;
      decryptedAccountNumber?: string;
      accountNumber?: string;
      branchName?: string;
      accountHolderName?: string;
    }>(`/api/v1/vendors/${vendorId}/bank-details/decrypted`);
    return {
      bankName: res.bankName,
      routingNumber: res.routingCode ?? res.routingNumber ?? '',
      accountNumber: res.decryptedAccountNumber ?? res.accountNumber ?? '',
      accountHolderName: res.accountHolderName ?? res.branchName ?? '',
    };
  },

  updateBankDetails: (
    vendorId: string,
    details: { bankName: string; routingNumber: string; accountNumber: string; accountHolderName: string }
  ) =>
    apiFetch<void>(`/api/v1/vendors/${vendorId}/bank-details`, {
      method: 'PUT',
      body: JSON.stringify(details),
    }),
};
