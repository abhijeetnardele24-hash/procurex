import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider, useAuth } from './AuthContext';
import { authApi } from '../api/authApi';
import { organizationApi } from '../api/organizationApi';

vi.mock('../api/authApi', () => ({
  authApi: {
    getMe: vi.fn(),
  },
}));

vi.mock('../api/organizationApi', () => ({
  organizationApi: {
    getOrganization: vi.fn(),
  },
}));

const profile = {
  id: 'user-1',
  organizationId: 'org-1',
  email: 'requester@procurex.io',
  firstName: 'Rachel',
  lastName: 'Requester',
  roles: ['REQUESTER'],
  status: 'ACTIVE' as const,
  mfaEnabled: false,
};

const organization = {
  id: 'org-1',
  code: 'ACME-GLOBAL',
  name: 'Acme Global Enterprises',
  baseCurrency: 'USD',
  status: 'ACTIVE',
};

const AuthProbe = () => {
  const { user, currentOrg, loading } = useAuth();
  return (
    <div>
      <span>{loading ? 'loading' : 'ready'}</span>
      <span>{user?.email || 'no-user'}</span>
      <span>{currentOrg?.name || 'no-organization'}</span>
    </div>
  );
};

describe('AuthProvider', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
  });

  it('hydrates the authenticated user and organization from the live API contracts', async () => {
    vi.mocked(authApi.getMe).mockResolvedValue(profile);
    vi.mocked(organizationApi.getOrganization).mockResolvedValue(organization);

    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    );

    expect(await screen.findByText('requester@procurex.io')).toBeDefined();
    expect(await screen.findByText('Acme Global Enterprises')).toBeDefined();
    await waitFor(() => expect(localStorage.getItem('px_tenant_id')).toBe('org-1'));
  });
});
