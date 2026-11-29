import { render, screen, waitFor, cleanup } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest';
import { ApiException } from '../../api/client';
import { authApi } from '../../api/authApi';

const mockLogin = vi.fn();
const mockVerifyMfa = vi.fn();

vi.mock('../../context/AuthContext', () => ({
  useAuth: () => ({
    login: mockLogin,
    verifyMfa: mockVerifyMfa,
    user: null,
    loading: false,
  }),
}));

vi.mock('../../api/authApi', () => ({
  authApi: {
    forgotPassword: vi.fn(),
    resetPassword: vi.fn(),
    acceptInvitation: vi.fn(),
  },
}));

describe('Slice 1 — Production Authentication UI Flows', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.unstubAllEnvs();
  });

  afterEach(() => {
    cleanup();
    vi.unstubAllEnvs();
  });

  it('hides all demo login buttons and passwords by default in production mode', async () => {
    vi.stubEnv('VITE_ENABLE_DEMO_LOGIN', 'false');
    vi.resetModules();
    const { LoginView } = await import('./LoginView');

    const { container } = render(
      <MemoryRouter initialEntries={['/login']}>
        <LoginView />
      </MemoryRouter>,
    );

    expect(screen.queryByTestId('demo-login-panel')).toBeNull();
    expect(container.querySelector('#btn-demo-admin')).toBeNull();
    expect(container.querySelector('#btn-demo-requester')).toBeNull();
    expect(screen.queryByText(/Demo@ProcureX2026!/)).toBeNull();
  });

  it('shows demo buttons only when VITE_ENABLE_DEMO_LOGIN=true in dev config', async () => {
    vi.stubEnv('VITE_ENABLE_DEMO_LOGIN', 'true');
    vi.resetModules();
    const { LoginView } = await import('./LoginView');

    render(
      <MemoryRouter initialEntries={['/login']}>
        <LoginView />
      </MemoryRouter>,
    );

    const demoBtn = await screen.findByRole('button', { name: /Procurement Administrator/i });
    const user = userEvent.setup();
    await user.click(demoBtn);

    expect((screen.getByLabelText(/Corporate Email Address/i) as HTMLInputElement).value).toBe('admin@procurex.io');
    expect((screen.getByLabelText(/^Password$/i) as HTMLInputElement).value).toBe('Demo@ProcureX2026!');
  });

  it('supports show/hide password toggle, prevents duplicate submits while loading, and shows non-enumerating error alert', async () => {
    vi.stubEnv('VITE_ENABLE_DEMO_LOGIN', 'false');
    vi.resetModules();
    const { LoginView } = await import('./LoginView');

    let rejectLogin!: (err: unknown) => void;
    mockLogin.mockImplementation(
      () =>
        new Promise((_, reject) => {
          rejectLogin = reject;
        }),
    );

    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={['/login']}>
        <LoginView />
      </MemoryRouter>,
    );

    const emailInput = screen.getByLabelText(/Corporate Email Address/i);
    const passwordInput = screen.getByLabelText(/^Password$/i) as HTMLInputElement;
    const toggleBtn = screen.getByRole('button', { name: /Show password/i });

    expect(passwordInput.type).toBe('password');
    await user.click(toggleBtn);
    expect(passwordInput.type).toBe('text');
    expect(screen.getByRole('button', { name: /Hide password/i })).toBeDefined();

    await user.type(emailInput, 'user@company.com');
    await user.type(passwordInput, 'StrongPass!1234');

    const submitBtn = screen.getByRole('button', { name: /Sign In to ProcureX/i }) as HTMLButtonElement;
    await user.click(submitBtn);
    await user.click(submitBtn);

    expect(mockLogin).toHaveBeenCalledTimes(1);
    expect(submitBtn.disabled).toBe(true);

    rejectLogin(new ApiException(401, 'Login failed: non-existent email', 'INVALID_CREDENTIALS'));

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('Invalid email or password');
    expect(alert.textContent).not.toContain('non-existent');
    expect(screen.getByRole('link', { name: /Forgot password\?/i }).getAttribute('href')).toBe('/forgot-password');
  });

  it('redirects cleanly to MFA challenge when mfaRequired is returned', async () => {
    vi.stubEnv('VITE_ENABLE_DEMO_LOGIN', 'false');
    vi.resetModules();
    const { LoginView } = await import('./LoginView');
    const { MfaChallengeView } = await import('./MfaChallengeView');

    mockLogin.mockResolvedValue({
      mfaRequired: true,
      challengeToken: 'chal-token-1',
      roles: [],
    });

    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={['/login']}>
        <Routes>
          <Route path="/login" element={<LoginView />} />
          <Route path="/mfa-challenge" element={<MfaChallengeView />} />
        </Routes>
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText(/Corporate Email Address/i), 'mfa@company.com');
    await user.type(screen.getByLabelText(/^Password$/i), 'ValidPassword!123');
    await user.click(screen.getByRole('button', { name: /Sign In to ProcureX/i }));

    expect(await screen.findByRole('heading', { name: /Two-Factor Authentication/i })).toBeDefined();
  });

  it('displays generic non-enumerating success state on ForgotPasswordView', async () => {
    vi.resetModules();
    const { ForgotPasswordView } = await import('./ForgotPasswordView');
    vi.mocked(authApi.forgotPassword).mockResolvedValue({ message: 'ok' });

    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={['/forgot-password']}>
        <ForgotPasswordView />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText(/Email Address/i), 'person@enterprise.com');
    await user.click(screen.getByRole('button', { name: /Send Reset Link/i }));

    const status = await screen.findByRole('status');
    expect(status.textContent).toContain('If an active account matches that email address');
    expect(status.textContent).not.toContain('person@enterprise.com');
    expect(screen.getByRole('link', { name: /Return to Sign In/i })).toBeDefined();
  });

  it('handles missing and expired tokens cleanly on ResetPasswordView without exposing raw tokens', async () => {
    vi.resetModules();
    const { ResetPasswordView } = await import('./ResetPasswordView');

    const first = render(
      <MemoryRouter initialEntries={['/reset-password']}>
        <ResetPasswordView />
      </MemoryRouter>,
    );
    expect(screen.getByRole('alert').textContent).toContain('missing or invalid');
    first.unmount();

    vi.mocked(authApi.resetPassword).mockRejectedValue(
      new ApiException(400, 'Token reset-secret-xyz is expired', 'TOKEN_EXPIRED'),
    );

    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={['/reset-password?token=reset-secret-xyz']}>
        <ResetPasswordView />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText(/^New Password$/i), 'Enterprise!2026');
    await user.type(screen.getByLabelText(/^Confirm Password$/i), 'Enterprise!2026');
    await user.click(screen.getByRole('button', { name: /Update Password/i }));

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('invalid, expired, or has already been used');
    expect(alert.textContent).not.toContain('reset-secret-xyz');
  });

  it('validates missing token, password confirmation match, and recovery flow on AcceptInvitationView', async () => {
    vi.resetModules();
    const { AcceptInvitationView } = await import('./AcceptInvitationView');

    const first = render(
      <MemoryRouter initialEntries={['/accept-invitation']}>
        <AcceptInvitationView />
      </MemoryRouter>,
    );
    expect(screen.getByRole('alert').textContent).toContain('Missing invitation token');
    expect(screen.getByRole('link', { name: /Return to Sign In/i })).toBeDefined();
    first.unmount();

    vi.mocked(authApi.acceptInvitation).mockRejectedValue(
      new ApiException(400, 'Invitation token expired', 'INVALID_TOKEN'),
    );

    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={['/accept-invitation?token=inv-token-123']}>
        <AcceptInvitationView />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText(/First Name/i), 'Alex');
    await user.type(screen.getByLabelText(/Last Name/i), 'Buyer');
    await user.type(screen.getByLabelText(/Create Password/i), 'ValidPass!2026');
    await user.type(screen.getByLabelText(/Confirm Password/i), 'Mismatch!2026');
    await user.click(screen.getByRole('button', { name: /Complete Registration/i }));

    expect((await screen.findByRole('alert')).textContent).toContain('Passwords do not match');

    const confirmInput = screen.getByLabelText(/Confirm Password/i);
    await user.clear(confirmInput);
    await user.type(confirmInput, 'ValidPass!2026');
    await user.click(screen.getByRole('button', { name: /Complete Registration/i }));

    await waitFor(() =>
      expect(screen.getByRole('alert').textContent).toContain('invalid, expired, or has already been used'),
    );
  });

  it('supports TOTP paste, backup recovery code mode, and invalid/rate-limited states on MfaChallengeView', async () => {
    vi.resetModules();
    const { MfaChallengeView } = await import('./MfaChallengeView');

    mockVerifyMfa
      .mockRejectedValueOnce(new ApiException(401, 'Invalid MFA code', 'INVALID_MFA_CODE'))
      .mockRejectedValueOnce(new ApiException(429, 'Locked', 'ACCOUNT_LOCKED'));

    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={[{ pathname: '/mfa-challenge', state: { challengeToken: 'chal-1', email: 'mfa@procurex.io' } }]}>
        <MfaChallengeView />
      </MemoryRouter>,
    );

    const input = screen.getByLabelText(/6-Digit Authenticator Code/i);
    await user.click(input);
    await user.paste('123 456');
    expect((input as HTMLInputElement).value).toBe('123456');

    await user.click(screen.getByRole('button', { name: /Verify & Proceed/i }));
    expect((await screen.findByRole('alert')).textContent).toContain('Invalid verification or recovery code');

    await user.click(screen.getByRole('button', { name: /Recovery Code/i }));
    const recInput = screen.getByLabelText(/Single-Use Backup Recovery Code/i);
    await user.type(recInput, 'ABCD-EFGH');
    await user.click(screen.getByRole('button', { name: /Verify & Proceed/i }));

    expect((await screen.findByRole('alert')).textContent).toContain('Too many verification attempts');
  });
});
