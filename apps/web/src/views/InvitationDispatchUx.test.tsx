import '@testing-library/jest-dom/vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const organizationApiMock = {
  listDepartments: vi.fn(),
  listLocations: vi.fn(),
  listUsers: vi.fn(),
  listDelegations: vi.fn(),
  inviteUser: vi.fn(),
};

const vendorApiMock = {
  listVendors: vi.fn(),
  inviteVendor: vi.fn(),
};

vi.mock('../api/organizationApi', () => ({ organizationApi: organizationApiMock }));
vi.mock('../api/vendorApi', () => ({ vendorApi: vendorApiMock }));

describe('Invitation dispatch UX', () => {
  beforeEach(() => {
    cleanup();
    vi.clearAllMocks();
    organizationApiMock.listDepartments.mockResolvedValue([]);
    organizationApiMock.listLocations.mockResolvedValue([]);
    organizationApiMock.listUsers.mockResolvedValue([]);
    organizationApiMock.listDelegations.mockResolvedValue([]);
    vendorApiMock.listVendors.mockResolvedValue([]);
  });

  afterEach(cleanup);

  it('shows queued-email confirmation without constructing an empty user invitation link', async () => {
    organizationApiMock.inviteUser.mockResolvedValue({
      invitationId: 'inv-1',
      status: 'QUEUED',
    });
    const { OrganizationAdminView } = await import('./organization/OrganizationAdminView');
    const user = userEvent.setup();

    render(<MemoryRouter><OrganizationAdminView /></MemoryRouter>);
    await waitFor(() => expect(organizationApiMock.listUsers).toHaveBeenCalled());
    await user.click(screen.getByRole('button', { name: /Invite team member/i }));
    await screen.findByRole('dialog');
    fireEvent.change(screen.getByLabelText(/Corporate email/i), { target: { value: 'new.user@example.com' } });
    fireEvent.change(screen.getByLabelText(/First name/i), { target: { value: 'New' } });
    fireEvent.change(screen.getByLabelText(/Last name/i), { target: { value: 'User' } });
    fireEvent.submit(screen.getByRole('button', { name: /Send invitation/i }).closest('form')!);

    await waitFor(() => expect(organizationApiMock.inviteUser).toHaveBeenCalledTimes(1));
    expect(await screen.findByText(/invitation email.*queued/i)).toBeInTheDocument();
    expect(screen.queryByDisplayValue(/accept-invitation\?token=$/i)).not.toBeInTheDocument();
  });

  it('shows queued-email confirmation without constructing an empty vendor registration link', async () => {
    vendorApiMock.inviteVendor.mockResolvedValue({
      invitationId: 'vendor-inv-1',
      status: 'QUEUED',
    });
    const { VendorDirectoryView } = await import('./vendors/VendorDirectoryView');
    const user = userEvent.setup();

    render(<MemoryRouter><VendorDirectoryView /></MemoryRouter>);
    await waitFor(() => expect(vendorApiMock.listVendors).toHaveBeenCalled());
    await user.click(screen.getByRole('button', { name: /Invite new vendor/i }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(dialog.querySelector('#invite-vendor-legal-name') as HTMLInputElement, { target: { value: 'Apex Supplies' } });
    fireEvent.change(dialog.querySelector('#invite-vendor-email') as HTMLInputElement, { target: { value: 'sales@apex.example' } });
    fireEvent.submit(dialog.querySelector('form')!);

    await waitFor(() => expect(vendorApiMock.inviteVendor).toHaveBeenCalledTimes(1));
    expect(await screen.findByText(/invitation email.*queued/i)).toBeInTheDocument();
    expect(screen.queryByDisplayValue(/vendor-register\?token=$/i)).not.toBeInTheDocument();
  });
});
