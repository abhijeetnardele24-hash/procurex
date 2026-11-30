import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as AuthContextModule from '../../context/AuthContext';
import { poApi } from '../../api/poApi';
import { vendorApi } from '../../api/vendorApi';
import { PurchaseOrderListView } from './PurchaseOrderListView';

vi.mock('../../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

vi.mock('../../api/poApi', () => ({
  poApi: {
    list: vi.fn(),
    createStandalone: vi.fn(),
  },
}));

vi.mock('../../api/vendorApi', () => ({
  vendorApi: {
    listVendors: vi.fn(),
  },
}));

describe('PurchaseOrderListView Direct PO Creation', () => {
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

    vi.mocked(poApi.list).mockResolvedValue([]);
  });

  it('loads approved vendors in a dropdown selector instead of a raw UUID field and creates a PO', async () => {
    vi.mocked(vendorApi.listVendors).mockResolvedValue([
      {
        id: 'ven-1',
        vendorCode: 'VND-100',
        name: 'Apex Supplies',
        legalName: 'Apex Supplies Ltd',
        status: 'APPROVED',
        createdAt: '2026-10-01T00:00:00Z',
      },
    ]);
    vi.mocked(poApi.createStandalone).mockResolvedValue({} as any);

    render(
      <MemoryRouter>
        <PurchaseOrderListView />
      </MemoryRouter>,
    );

    const openBtn = await screen.findByRole('button', { name: /Create Purchase Order/i });
    fireEvent.click(openBtn);

    expect(await screen.findByRole('dialog')).toBeDefined();
    expect(vendorApi.listVendors).toHaveBeenCalledWith('APPROVED');
    expect(screen.queryByPlaceholderText('Vendor UUID...')).toBeNull();

    const vendorSelect = await screen.findByLabelText('Approved Vendor *');
    fireEvent.change(vendorSelect, { target: { value: 'ven-1' } });

    const descInput = screen.getByLabelText('Line 1 description');
    fireEvent.change(descInput, { target: { value: 'Ergonomic Chairs' } });

    fireEvent.click(screen.getByRole('button', { name: '+ Add Line' }));
    const line2Desc = screen.getByLabelText('Line 2 description');
    fireEvent.change(line2Desc, { target: { value: 'Monitor Arms' } });

    fireEvent.click(screen.getAllByRole('button', { name: 'Create Purchase Order' })[1]);

    await waitFor(() =>
      expect(poApi.createStandalone).toHaveBeenCalledWith(
        expect.objectContaining({
          vendorId: 'ven-1',
          lines: expect.arrayContaining([
            expect.objectContaining({ description: 'Ergonomic Chairs' }),
            expect.objectContaining({ description: 'Monitor Arms' }),
          ]),
        }),
      ),
    );
  });

  it('shows warning and disables submit when no approved vendors exist', async () => {
    vi.mocked(vendorApi.listVendors).mockResolvedValue([]);

    render(
      <MemoryRouter>
        <PurchaseOrderListView />
      </MemoryRouter>,
    );

    fireEvent.click(await screen.findByRole('button', { name: /Create Purchase Order/i }));

    expect(
      await screen.findByText(
        'No approved suppliers are currently available. Approve a vendor before creating a direct PO.',
      ),
    ).toBeDefined();

    const submitButtons = screen.getAllByRole('button', { name: 'Create Purchase Order' });
    expect((submitButtons[1] as HTMLButtonElement).disabled).toBe(true);
  });

  it('shows only vendor-visible PO status filters for VENDOR_USER', async () => {
    vi.mocked(AuthContextModule.useAuth).mockReturnValue({
      hasRole: (role: string) => role === 'VENDOR_USER',
    } as any);

    render(
      <MemoryRouter>
        <PurchaseOrderListView />
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Issued' })).toBeDefined();
    });
    expect(screen.getByRole('button', { name: 'Acknowledged' })).toBeDefined();
    expect(screen.getByRole('button', { name: 'Partially Received' })).toBeDefined();
    expect(screen.getByRole('button', { name: 'Completed' })).toBeDefined();
    expect(screen.getByRole('button', { name: 'Cancelled' })).toBeDefined();
    expect(screen.queryByRole('button', { name: 'Pending Approval' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Approved' })).toBeNull();
  });
});
