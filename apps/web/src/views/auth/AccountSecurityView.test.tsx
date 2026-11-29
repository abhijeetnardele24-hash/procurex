import '@testing-library/jest-dom/vitest';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { AccountSecurityView } from './AccountSecurityView';
import { authApi } from '../../api/authApi';

const mockRetryAuth = vi.fn().mockResolvedValue(undefined);
const mockLogout = vi.fn().mockResolvedValue(undefined);

let currentMfaEnabled = false;

vi.mock('../../context/AuthContext', () => ({
  useAuth: () => ({
    user: {
      id: 'user-1',
      organizationId: 'org-1',
      email: 'admin@procurex.io',
      firstName: 'Ada',
      lastName: 'Admin',
      roles: ['ADMINISTRATOR'],
      mfaEnabled: currentMfaEnabled,
      status: 'ACTIVE',
    },
    retryAuth: mockRetryAuth,
    logout: mockLogout,
  }),
}));

vi.mock('../../api/authApi', () => ({
  authApi: {
    getSessions: vi.fn(),
    changePassword: vi.fn(),
    enrollMfa: vi.fn(),
    confirmMfa: vi.fn(),
    disableMfa: vi.fn(),
    regenerateRecoveryCodes: vi.fn(),
    revokeSession: vi.fn(),
    revokeAllSessions: vi.fn(),
  },
}));

describe('AccountSecurityView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    currentMfaEnabled = false;
    vi.mocked(authApi.getSessions).mockResolvedValue([
      {
        id: 'sess-1',
        ipAddress: '10.0.0.1',
        userAgent: 'Mozilla/5.0 Chrome',
        createdAt: '2026-11-29T00:00:00Z',
        lastActivityAt: '2026-11-29T01:00:00Z',
        expiresAt: '2026-11-29T02:00:00Z',
        isCurrent: true,
      },
      {
        id: 'sess-2',
        ipAddress: '198.51.100.9',
        userAgent: 'Safari/18.0',
        createdAt: '2026-11-28T00:00:00Z',
        lastActivityAt: '2026-11-28T12:00:00Z',
        expiresAt: '2026-11-29T12:00:00Z',
        isCurrent: false,
      },
    ]);
  });

  it('validates and submits password change', async () => {
    const user = userEvent.setup();
    vi.mocked(authApi.changePassword).mockResolvedValue({ message: 'Password updated successfully.' });

    render(
      <MemoryRouter>
        <AccountSecurityView />
      </MemoryRouter>
    );

    await user.type(screen.getByLabelText(/Current Password/i), 'OldPass!12345');
    await user.type(screen.getByLabelText(/^New Password$/i), 'NewStr0ng!Pass#99');
    await user.type(screen.getByLabelText(/Confirm New Password/i), 'NewStr0ng!Pass#99');
    await user.click(screen.getByRole('button', { name: /Update Password/i }));

    await waitFor(() => {
      expect(authApi.changePassword).toHaveBeenCalledWith('OldPass!12345', 'NewStr0ng!Pass#99');
    });
    expect(await screen.findByText(/Password updated successfully/i)).toBeInTheDocument();
  });

  it('supports TOTP MFA enrollment, recovery codes display, and confirmation', async () => {
    const user = userEvent.setup();
    vi.mocked(authApi.enrollMfa).mockResolvedValue({
      secretKey: 'JBSWY3DPEHPK3PXP',
      otpAuthUrl: 'otpauth://totp/ProcureX:admin@procurex.io?secret=JBSWY3DPEHPK3PXP&issuer=ProcureX',
      recoveryCodes: ['ABCD1234EF', 'GHJK5678LM'],
    });
    vi.mocked(authApi.confirmMfa).mockResolvedValue({ message: 'MFA successfully enabled.' });

    render(
      <MemoryRouter>
        <AccountSecurityView />
      </MemoryRouter>
    );

    await user.click(screen.getByRole('button', { name: /Enable Two-Factor Authentication/i }));
    expect(await screen.findByText('JBSWY3DPEHPK3PXP')).toBeInTheDocument();
    expect(screen.getByText('ABCD1234EF')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/6-Digit Verification Code/i), '654321');
    await user.click(screen.getByRole('button', { name: /Confirm & Enable/i }));

    await waitFor(() => {
      expect(authApi.confirmMfa).toHaveBeenCalledWith('654321');
      expect(mockRetryAuth).toHaveBeenCalled();
    });
  });

  it('lists active sessions and revokes an individual session', async () => {
    const user = userEvent.setup();
    vi.mocked(authApi.revokeSession).mockResolvedValue({ message: 'Session revoked successfully.' });

    render(
      <MemoryRouter>
        <AccountSecurityView />
      </MemoryRouter>
    );

    expect(await screen.findByText('Mozilla/5.0 Chrome')).toBeInTheDocument();
    expect(screen.getByText('Safari/18.0')).toBeInTheDocument();

    const revokeButtons = screen.getAllByRole('button', { name: /^Revoke$/i });
    await user.click(revokeButtons[1]);

    await waitFor(() => {
      expect(authApi.revokeSession).toHaveBeenCalledWith('sess-2');
    });
    expect(screen.queryByText('Safari/18.0')).not.toBeInTheDocument();
  });
});
