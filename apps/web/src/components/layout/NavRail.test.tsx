import { render, screen } from '@testing-library/react';
import { BrowserRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { NavRail } from './NavRail';
import { useAuth } from '../../context/AuthContext';

vi.mock('../../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

describe('NavRail (5-Role Navigation Permissions)', () => {
  const mockLogout = vi.fn();

  beforeEach(() => {
    vi.clearAllMocks();
  });

  const renderNavRailWithRole = (roles: string[], email: string, firstName: string, lastName: string) => {
    vi.mocked(useAuth).mockReturnValue({
      user: {
        id: 'u-1',
        organizationId: 'org-1',
        email,
        firstName,
        lastName,
        roles,
        status: 'ACTIVE',
        mfaEnabled: false,
      },
      organizations: [],
      currentOrg: { id: 'org-1', code: 'ACME', name: 'Acme Corp', baseCurrency: 'USD', status: 'ACTIVE' },
      loading: false,
      login: vi.fn(),
      verifyMfa: vi.fn(),
      logout: mockLogout,
      selectOrganization: vi.fn(),
      hasRole: (role: string) => roles.includes(role) || roles.includes('ADMINISTRATOR'),
    });

    return render(
      <BrowserRouter>
        <NavRail />
      </BrowserRouter>,
    );
  };

  it('renders administrator navigation with governance, audit trail, and user management', () => {
    renderNavRailWithRole(['ADMINISTRATOR'], 'admin@procurex.io', 'Alex', 'Admin');

    expect(screen.getByText('Administrator')).toBeDefined();
    expect(screen.getByText('Requisitions')).toBeDefined();
    expect(screen.getByText('Approvals')).toBeDefined();
    expect(screen.getByText('Approval Matrix')).toBeDefined();
    expect(screen.getByText('Vendors')).toBeDefined();
    expect(screen.getByText('Catalog Master')).toBeDefined();
    expect(screen.getByText('Org & Users')).toBeDefined();
    expect(screen.getByText('Audit Trail')).toBeDefined();
  });

  it('renders requester navigation and conceals administrative/governance routes', () => {
    renderNavRailWithRole(['REQUESTER'], 'requester@procurex.io', 'Rachel', 'Requester');

    expect(screen.getByText('Requester')).toBeDefined();
    expect(screen.getByText('Requisitions')).toBeDefined();
    expect(screen.getByText('Catalog Master')).toBeDefined();

    expect(screen.queryByText('Approvals')).toBeNull();
    expect(screen.queryByText('Org & Users')).toBeNull();
    expect(screen.queryByText('Audit Trail')).toBeNull();
  });

  it('renders approver navigation with approval inbox and matrix, without org admin', () => {
    renderNavRailWithRole(['APPROVER'], 'approver@procurex.io', 'David', 'Approver');

    expect(screen.getByText('Approver')).toBeDefined();
    expect(screen.getByText('Requisitions')).toBeDefined();
    expect(screen.getByText('Approvals')).toBeDefined();
    expect(screen.queryByText('Approval Matrix')).toBeNull();

    expect(screen.queryByText('Org & Users')).toBeNull();
    expect(screen.queryByText('Audit Trail')).toBeNull();
  });

  it('renders procurement manager navigation with vendor directory and catalog', () => {
    renderNavRailWithRole(['PROCUREMENT_MANAGER'], 'manager@procurex.io', 'Morgan', 'Manager');

    expect(screen.getByText('Procurement Manager')).toBeDefined();
    expect(screen.getByText('Requisitions')).toBeDefined();
    expect(screen.getByText('Vendors')).toBeDefined();
    expect(screen.getByText('Catalog Master')).toBeDefined();

    expect(screen.queryByText('Org & Users')).toBeNull();
    expect(screen.queryByText('Audit Trail')).toBeNull();
  });

  it('isolates vendor user from internal requisitions, approvals, and admin views', () => {
    renderNavRailWithRole(['VENDOR_USER'], 'vendor@apexsupplies.com', 'Victor', 'Vendor');

    expect(screen.getByText('Vendor')).toBeDefined();
    expect(screen.getByText('Vendor Profile')).toBeDefined();

    expect(screen.queryByText('Requisitions')).toBeNull();
    expect(screen.queryByText('Approvals')).toBeNull();
    expect(screen.queryByText('Catalog Master')).toBeNull();
    expect(screen.queryByText('Org & Users')).toBeNull();
    expect(screen.queryByText('Audit Trail')).toBeNull();
  });
});
