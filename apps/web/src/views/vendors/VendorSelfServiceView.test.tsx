import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { VendorSelfServiceView } from './VendorSelfServiceView';
import { vendorApi, VendorSelfProfile } from '../../api/vendorApi';

vi.mock('../../api/vendorApi', () => ({
  vendorApi: {
    getMyProfile: vi.fn(),
    updateMyProfile: vi.fn(),
  },
}));

const mockProfile: VendorSelfProfile = {
  id: 'vendor-1',
  organizationId: 'org-1',
  vendorCode: 'VND-000101',
  name: 'Apex Supplies Global',
  legalName: 'Apex Supplies Global Inc.',
  taxId: 'US-EIN-98-7654321',
  businessType: 'MANUFACTURER',
  primaryContactName: 'Victor Vendor',
  primaryContactEmail: 'vendor@apexsupplies.com',
  primaryContactPhone: '+1-408-555-0199',
  addressLine1: '100 Innovation Way',
  city: 'San Jose',
  state: 'CA',
  postalCode: '95110',
  country: 'USA',
  paymentTermsDays: 30,
  status: 'APPROVED',
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
  bankDetails: {
    id: 'bank-1',
    vendorId: 'vendor-1',
    bankName: 'Silicon Valley Commercial Bank',
    accountNumberMask: '****9904',
    routingCode: '121000358',
    branchName: 'San Jose Corporate Branch',
    accountType: 'CURRENT',
  },
  documents: [
    {
      id: 'doc-1',
      vendorId: 'vendor-1',
      documentType: 'TAX_REGISTRATION',
      documentName: 'apex-supplies-w9-2026.pdf',
      verificationStatus: 'VERIFIED',
      isExpired: false,
      createdAt: '2026-01-01T00:00:00Z',
    },
  ],
};

describe('VendorSelfServiceView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders company details, masked bank info, and compliance docs without exposing raw bank account', async () => {
    vi.mocked(vendorApi.getMyProfile).mockResolvedValue(mockProfile);

    render(
      <MemoryRouter>
        <VendorSelfServiceView />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getAllByText('Apex Supplies Global Inc.').length).toBeGreaterThan(0);
    });

    expect(screen.getByText('VND-000101')).toBeDefined();
    expect(screen.getByText('Silicon Valley Commercial Bank')).toBeDefined();
    expect(screen.getByText('****9904')).toBeDefined();
    expect(screen.getByText('apex-supplies-w9-2026.pdf')).toBeDefined();
    expect(screen.queryByText('409288119904')).toBeNull();
  });

  it('updates allowed contact fields via updateMyProfile', async () => {
    vi.mocked(vendorApi.getMyProfile).mockResolvedValue(mockProfile);
    vi.mocked(vendorApi.updateMyProfile).mockResolvedValue({
      ...mockProfile,
      primaryContactPhone: '+1-408-555-0200',
    });

    render(
      <MemoryRouter>
        <VendorSelfServiceView />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('Edit Contact Profile')).toBeDefined();
    });

    fireEvent.click(screen.getByText('Edit Contact Profile'));
    fireEvent.change(screen.getByLabelText(/Phone Number/i), {
      target: { value: '+1-408-555-0200' },
    });
    fireEvent.click(screen.getByText('Save Contact Details'));

    await waitFor(() => {
      expect(vendorApi.updateMyProfile).toHaveBeenCalledWith(
        expect.objectContaining({
          primaryContactName: 'Victor Vendor',
          primaryContactEmail: 'vendor@apexsupplies.com',
          primaryContactPhone: '+1-408-555-0200',
        })
      );
    });

    expect(screen.getByText('Contact and address details updated successfully.')).toBeDefined();
  });
});
