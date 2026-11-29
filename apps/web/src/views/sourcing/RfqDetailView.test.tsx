import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as AuthContextModule from '../../context/AuthContext';
import { quotationApi } from '../../api/quotationApi';
import { rfqApi, RfqDetail } from '../../api/rfqApi';
import { vendorApi } from '../../api/vendorApi';
import { RfqDetailView } from './RfqDetailView';

vi.mock('../../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

vi.mock('../../api/rfqApi', () => ({
  rfqApi: {
    getById: vi.fn(),
    getClarifications: vi.fn(),
    inviteVendors: vi.fn(),
    publish: vi.fn(),
    updateStatus: vi.fn(),
    extendDeadline: vi.fn(),
    addClarification: vi.fn(),
  },
}));

vi.mock('../../api/quotationApi', () => ({
  quotationApi: {
    listByRfq: vi.fn(),
  },
}));

vi.mock('../../api/vendorApi', () => ({
  vendorApi: {
    listVendors: vi.fn(),
  },
}));

const baseRfq: RfqDetail = {
  id: 'rfq-1',
  orgId: 'org-1',
  rfqNumber: 'RFQ-2026-0001',
  title: 'Enterprise Workstations',
  description: 'Annual hardware refresh',
  currency: 'USD',
  status: 'DRAFT',
  responseDeadline: '2026-12-31T17:00:00Z',
  version: 1,
  createdBy: 'usr-admin',
  createdAt: '2026-11-01T10:00:00Z',
  updatedAt: '2026-11-01T10:00:00Z',
  lines: [
    {
      id: 'line-1',
      lineNumber: 1,
      description: 'Laptop 16-inch',
      quantity: 10,
      unitOfMeasure: 'UNIT',
    },
  ],
  invitations: [
    {
      id: 'inv-1',
      vendorId: 'ven-already',
      vendorName: 'Existing Invited Vendor',
      status: 'INVITED',
      invitedAt: '2026-11-01T10:05:00Z',
    },
  ],
};

describe('RfqDetailView Invite Supplier Workflow', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContextModule, 'useAuth').mockReturnValue({
      user: {
        id: 'usr-admin',
        organizationId: 'org-1',
        email: 'admin@procurex.io',
        firstName: 'Alex',
        lastName: 'Admin',
        roles: ['ADMINISTRATOR'],
        status: 'ACTIVE',
        mfaEnabled: false,
      },
      organizations: [],
      currentOrg: { id: 'org-1', code: 'ACME', name: 'Acme', baseCurrency: 'USD', status: 'ACTIVE' },
      loading: false,
      login: vi.fn(),
      verifyMfa: vi.fn(),
      logout: vi.fn(),
      selectOrganization: vi.fn(),
      hasRole: (role: string) => role === 'ADMINISTRATOR',
    });

    vi.mocked(rfqApi.getById).mockResolvedValue(baseRfq);
    vi.mocked(rfqApi.getClarifications).mockResolvedValue([]);
    vi.mocked(quotationApi.listByRfq).mockResolvedValue([]);
  });

  const renderView = () =>
    render(
      <MemoryRouter initialEntries={['/rfqs/rfq-1']}>
        <Routes>
          <Route path="/rfqs/:id" element={<RfqDetailView />} />
        </Routes>
      </MemoryRouter>,
    );

  it('opens accessible Invite Eligible Suppliers modal, excludes already-invited vendors, and invites selected vendor', async () => {
    vi.mocked(vendorApi.listVendors).mockResolvedValue([
      {
        id: 'ven-already',
        vendorCode: 'VND-001',
        name: 'Existing Invited Vendor',
        legalName: 'Existing Invited Vendor LLC',
        primaryContactEmail: 'existing@vendor.com',
        status: 'APPROVED',
        createdAt: '2026-10-01T00:00:00Z',
      },
      {
        id: 'ven-new',
        vendorCode: 'VND-002',
        name: 'Apex Supplies',
        legalName: 'Apex Supplies Inc',
        primaryContactEmail: 'vendor@apexsupplies.com',
        status: 'APPROVED',
        createdAt: '2026-10-02T00:00:00Z',
      },
    ]);

    vi.mocked(rfqApi.inviteVendors).mockResolvedValue({
      ...baseRfq,
      invitations: [
        ...(baseRfq.invitations || []),
        {
          id: 'inv-2',
          vendorId: 'ven-new',
          vendorName: 'Apex Supplies Inc',
          status: 'INVITED',
          invitedAt: '2026-11-02T10:00:00Z',
        },
      ],
    });

    renderView();

    const vendorsTab = await screen.findByRole('button', { name: /Invited Vendors/i });
    fireEvent.click(vendorsTab);

    const inviteBtn = screen.getByRole('button', { name: /Invite Supplier/i });
    fireEvent.click(inviteBtn);

    expect(await screen.findByRole('dialog')).toBeDefined();
    expect(vendorApi.listVendors).toHaveBeenCalledWith('APPROVED');
    expect(await screen.findByText(/Apex Supplies Inc/)).toBeDefined();
    expect(screen.queryByText(/Existing Invited Vendor LLC/)).toBeNull();

    const checkbox = screen.getByRole('checkbox');
    fireEvent.click(checkbox);

    fireEvent.click(screen.getByRole('button', { name: 'Invite Selected (1)' }));

    await waitFor(() => expect(rfqApi.inviteVendors).toHaveBeenCalledWith('rfq-1', ['ven-new']));
    expect(await screen.findByText('Invited 1 approved supplier(s) to this RFQ.')).toBeDefined();
  });

  it('surfaces inline error when loading approved vendors fails', async () => {
    vi.mocked(vendorApi.listVendors).mockRejectedValue(new Error('Vendor directory unavailable'));

    renderView();

    fireEvent.click(await screen.findByRole('button', { name: /Invited Vendors/i }));
    fireEvent.click(screen.getByRole('button', { name: /Invite Supplier/i }));

    expect(await screen.findByText('Vendor directory unavailable')).toBeDefined();
  });
});
