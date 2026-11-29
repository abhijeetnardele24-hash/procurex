import { render, screen, waitFor, cleanup } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider, useAuth } from '../context/AuthContext';
import { ServiceUnavailableState } from '../components/common/ServiceUnavailableState';
import { authApi } from '../api/authApi';
import { organizationApi } from '../api/organizationApi';
import { ApiException } from '../api/client';

vi.mock('../api/authApi', () => ({
  authApi: {
    getMe: vi.fn(),
    login: vi.fn(),
    verifyMfa: vi.fn(),
    logout: vi.fn(),
  },
}));

vi.mock('../api/organizationApi', () => ({
  organizationApi: {
    getOrganization: vi.fn(),
  },
}));

const SessionStatusProbe = () => {
  const { user, loading, serviceUnavailable, sessionExpired, retryAuth } = useAuth();
  if (loading) return <div>loading-auth</div>;
  if (serviceUnavailable && !user) {
    return <ServiceUnavailableState retrying={loading} onRetry={() => retryAuth?.()} />;
  }
  return (
    <div>
      <span>user:{user ? user.email : 'none'}</span>
      <span>expired:{sessionExpired ? 'yes' : 'no'}</span>
    </div>
  );
};

describe('Slice 3 — Operational Service Wakeup, Timeout & Session Expiry UX', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
  });

  afterEach(() => {
    cleanup();
  });

  it('renders friendly wake-up state without infrastructure leaks and recovers on Retry', async () => {
    vi.mocked(authApi.getMe)
      .mockRejectedValueOnce(new ApiException(504, 'Timeout', 'REQUEST_TIMEOUT'))
      .mockResolvedValueOnce({
        id: 'u-1',
        organizationId: 'org-1',
        email: 'admin@procurex.io',
        firstName: 'Admin',
        lastName: 'User',
        roles: ['ADMINISTRATOR'],
        status: 'ACTIVE',
        mfaEnabled: false,
      });
    vi.mocked(organizationApi.getOrganization).mockResolvedValue({
      id: 'org-1',
      code: 'ACME',
      name: 'Acme Procurement',
      baseCurrency: 'USD',
      status: 'ACTIVE',
    });

    const user = userEvent.setup();
    render(
      <MemoryRouter>
        <AuthProvider>
          <SessionStatusProbe />
        </AuthProvider>
      </MemoryRouter>,
    );

    const heading = await screen.findByRole('heading', { name: /Service Waking Up/i });
    expect(heading).toBeDefined();
    expect(screen.getByText(/Free-tier services can take 30 to 60 seconds/i)).toBeDefined();
    expect(screen.getByRole('link', { name: /Return to Sign In/i }).getAttribute('href')).toBe('/login');

    await user.click(screen.getByRole('button', { name: /Retry Connection/i }));
    expect(await screen.findByText('user:admin@procurex.io')).toBeDefined();
  });

  it('clears authenticated state and flags sessionExpired on px:session-expired event', async () => {
    localStorage.setItem('px_tenant_id', 'org-1');
    vi.mocked(authApi.getMe).mockResolvedValue({
      id: 'u-1',
      organizationId: 'org-1',
      email: 'buyer@procurex.io',
      firstName: 'Buyer',
      lastName: 'User',
      roles: ['REQUESTER'],
      status: 'ACTIVE',
      mfaEnabled: false,
    });
    vi.mocked(organizationApi.getOrganization).mockResolvedValue({
      id: 'org-1',
      code: 'ACME',
      name: 'Acme Procurement',
      baseCurrency: 'USD',
      status: 'ACTIVE',
    });

    render(
      <MemoryRouter>
        <AuthProvider>
          <SessionStatusProbe />
        </AuthProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('user:buyer@procurex.io')).toBeDefined();

    window.dispatchEvent(new CustomEvent('px:session-expired'));

    await waitFor(() => {
      expect(screen.getByText('user:none')).toBeDefined();
      expect(screen.getByText('expired:yes')).toBeDefined();
      expect(localStorage.getItem('px_tenant_id')).toBeNull();
    });
  });
});
