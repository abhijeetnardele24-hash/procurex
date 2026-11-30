import { render, screen } from '@testing-library/react';
import { BrowserRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as AuthContextModule from '../../context/AuthContext';
import { NavRail } from './NavRail';

vi.mock('../../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

describe('NavRail (4-Role Navigation Permissions)', () => {
  const mockLogout = vi.fn();

  beforeEach(() => {
    vi.clearAllMocks();
  });

  const renderNavRailWithRole = (roles: string[], email: string, firstName: string, lastName: string) => {
    vi.spyOn(AuthContextModule, 'useAuth').mockReturnValue({
      user: {
        id: 'usr-1',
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

  it('renders procurement administrator navigation with governance, audit trail, catalog, and user management', () => {
    renderNavRailWithRole(['ADMINISTRATOR'], 'admin@procurex.io', 'Alex', 'Admin');

    expect(screen.getByText('Procurement Administrator')).toBeDefined();
    expect(screen.getByText('Requisitions')).toBeDefined();
    expect(screen.getByText('Approval Inbox')).toBeDefined();
    expect(screen.getByText('Approval Rules')).toBeDefined();
    expect(screen.getByText('Vendors')).toBeDefined();
    expect(screen.getByText('Catalog Master')).toBeDefined();
    expect(screen.getByText('Organization & Users')).toBeDefined();
    expect(screen.getByText('Audit Trail')).toBeDefined();
    expect(screen.getByText('Data Explorer')).toBeDefined();
  });

  it('renders requester navigation and conceals administrative/governance routes', () => {
    renderNavRailWithRole(['REQUESTER'], 'requester@procurex.io', 'Rachel', 'Requester');

    expect(screen.getByText('Requester')).toBeDefined();
    expect(screen.getByText('Requisitions')).toBeDefined();
    expect(screen.getByText('Catalog Master')).toBeDefined();

    expect(screen.queryByText('Approval Inbox')).toBeNull();
    expect(screen.queryByText('Organization & Users')).toBeNull();
    expect(screen.queryByText('Audit Trail')).toBeNull();
  });

  it('renders approver navigation with approval inbox, without org admin', () => {
    renderNavRailWithRole(['APPROVER'], 'approver@procurex.io', 'David', 'Approver');

    expect(screen.getByText('Approver')).toBeDefined();
    expect(screen.getByText('Requisitions')).toBeDefined();
    expect(screen.getByText('Approval Inbox')).toBeDefined();
    expect(screen.queryByText('Approval Rules')).toBeNull();

    expect(screen.queryByText('Organization & Users')).toBeNull();
    expect(screen.queryByText('Audit Trail')).toBeNull();
  });

  it('isolates vendor user from internal requisitions, approvals, and admin views', () => {
    renderNavRailWithRole(['VENDOR_USER'], 'vendor@apexsupplies.com', 'Victor', 'Vendor');

    expect(screen.getByText('Vendor User')).toBeDefined();
    const vendorProfileLink = screen.getByText('Vendor Profile').closest('a');
    expect(vendorProfileLink?.getAttribute('href')).toBe('/vendors/me');
    const scorecardLink = screen.getByText('Performance Scorecard').closest('a');
    expect(scorecardLink?.getAttribute('href')).toBe('/vendors/my-scorecard');

    expect(screen.queryByText('Requisitions')).toBeNull();
    expect(screen.queryByText('Approval Inbox')).toBeNull();
    expect(screen.queryByText('Catalog Master')).toBeNull();
    expect(screen.queryByText('Organization & Users')).toBeNull();
    expect(screen.queryByText('Audit Trail')).toBeNull();
  });
});
