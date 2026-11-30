import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  CheckCircle2,
  Copy,
  KeyRound,
  Laptop,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  Trash2,
} from 'lucide-react';
import { authApi } from '../../api/authApi';
import { ApiException } from '../../api/client';
import { useAuth } from '../../context/AuthContext';
import { ModalDialog } from '../../components/common/ModalDialog';
import { validatePasswordPolicy } from './authValidation';

const PASSWORD_REQUIREMENTS = [
  { id: 'length', label: 'At least 12 characters', test: (pw: string) => pw.length >= 12 },
  { id: 'upper', label: 'At least one uppercase letter', test: (pw: string) => /[A-Z]/.test(pw) },
  { id: 'lower', label: 'At least one lowercase letter', test: (pw: string) => /[a-z]/.test(pw) },
  { id: 'digit', label: 'At least one number', test: (pw: string) => /[0-9]/.test(pw) },
  { id: 'special', label: 'At least one special character', test: (pw: string) => /[^a-zA-Z0-9]/.test(pw) },
];

interface ActiveSession {
  id: string;
  ipAddress: string;
  userAgent: string;
  createdAt: string;
  lastActivityAt: string;
  expiresAt: string;
  isCurrent: boolean;
}

export const AccountSecurityView: React.FC = () => {
  const { user, retryAuth } = useAuth();

  // Change password state
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [pwSaving, setPwSaving] = useState(false);
  const [pwError, setPwError] = useState('');
  const [pwSuccess, setPwSuccess] = useState('');

  // MFA state
  const [mfaEnrollment, setMfaEnrollment] = useState<{
    secretKey: string;
    otpAuthUrl: string;
    recoveryCodes: string[];
  } | null>(null);
  const [mfaConfirmCode, setMfaConfirmCode] = useState('');
  const [mfaBusy, setMfaBusy] = useState(false);
  const [mfaError, setMfaError] = useState('');
  const [mfaSuccess, setMfaSuccess] = useState('');
  const [copiedSecret, setCopiedSecret] = useState(false);

  // MFA disable / regenerate modals
  const [showDisableMfaModal, setShowDisableMfaModal] = useState(false);
  const [showRegenModal, setShowRegenModal] = useState(false);
  const [mfaActionPassword, setMfaActionPassword] = useState('');
  const [mfaActionError, setMfaActionError] = useState('');
  const [regeneratedCodes, setRegeneratedCodes] = useState<string[] | null>(null);

  // Sessions state
  const [sessions, setSessions] = useState<ActiveSession[]>([]);
  const [sessionsLoading, setSessionsLoading] = useState(true);
  const [sessionsError, setSessionsError] = useState('');
  const [revokingId, setRevokingId] = useState<string | null>(null);
  const [showRevokeAllModal, setShowRevokeAllModal] = useState(false);
  const [revokingAll, setRevokingAll] = useState(false);

  const loadSessions = useCallback(async () => {
    setSessionsLoading(true);
    setSessionsError('');
    try {
      const data = await authApi.getSessions();
      setSessions(data);
    } catch (err) {
      setSessionsError(err instanceof Error ? err.message : 'Unable to load active sessions.');
    } finally {
      setSessionsLoading(false);
    }
  }, []);

  useEffect(() => {
    loadSessions();
  }, [loadSessions]);

  const passwordPolicyError = validatePasswordPolicy(newPassword);

  const handleChangePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setPwError('');
    setPwSuccess('');

    if (!currentPassword) {
      setPwError('Enter your current password.');
      return;
    }
    if (passwordPolicyError) {
      setPwError(passwordPolicyError);
      return;
    }
    if (newPassword !== confirmPassword) {
      setPwError('New password and confirmation do not match.');
      return;
    }

    setPwSaving(true);
    try {
      const res = await authApi.changePassword(currentPassword, newPassword);
      setPwSuccess(res.message || 'Password updated successfully.');
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
    } catch (err) {
      setPwError(err instanceof ApiException ? err.message : 'Failed to update password.');
    } finally {
      setPwSaving(false);
    }
  };

  const handleStartMfaEnroll = async () => {
    setMfaBusy(true);
    setMfaError('');
    setMfaSuccess('');
    setRegeneratedCodes(null);
    try {
      const res = await authApi.enrollMfa();
      setMfaEnrollment(res);
      setMfaConfirmCode('');
    } catch (err) {
      setMfaError(err instanceof ApiException ? err.message : 'Unable to start MFA enrollment.');
    } finally {
      setMfaBusy(false);
    }
  };

  const handleConfirmMfa = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!/^\d{6}$/.test(mfaConfirmCode.trim())) {
      setMfaError('Enter the 6-digit code from your authenticator app.');
      return;
    }
    setMfaBusy(true);
    setMfaError('');
    try {
      const res = await authApi.confirmMfa(mfaConfirmCode.trim());
      setMfaSuccess(res.message || 'Two-factor authentication is now enabled.');
      setMfaEnrollment(null);
      setMfaConfirmCode('');
      if (retryAuth) {
        await retryAuth();
      }
    } catch (err) {
      setMfaError(err instanceof ApiException ? err.message : 'Invalid verification code.');
    } finally {
      setMfaBusy(false);
    }
  };

  const handleDisableMfa = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!mfaActionPassword) {
      setMfaActionError('Current password is required.');
      return;
    }
    setMfaBusy(true);
    setMfaActionError('');
    try {
      const res = await authApi.disableMfa(mfaActionPassword);
      setShowDisableMfaModal(false);
      setMfaActionPassword('');
      setMfaSuccess(res.message);
      setRegeneratedCodes(null);
      if (retryAuth) {
        await retryAuth();
      }
    } catch (err) {
      setMfaActionError(err instanceof ApiException ? err.message : 'Failed to disable MFA.');
    } finally {
      setMfaBusy(false);
    }
  };

  const handleRegenerateCodes = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!mfaActionPassword) {
      setMfaActionError('Current password is required.');
      return;
    }
    setMfaBusy(true);
    setMfaActionError('');
    try {
      const res = await authApi.regenerateRecoveryCodes(mfaActionPassword);
      setShowRegenModal(false);
      setMfaActionPassword('');
      setRegeneratedCodes(res.recoveryCodes);
      setMfaSuccess('New backup recovery codes generated. Save them in a secure password manager.');
    } catch (err) {
      setMfaActionError(err instanceof ApiException ? err.message : 'Failed to regenerate recovery codes.');
    } finally {
      setMfaBusy(false);
    }
  };

  const handleRevokeSession = async (sessionId: string) => {
    setRevokingId(sessionId);
    setSessionsError('');
    try {
      await authApi.revokeSession(sessionId);
      setSessions((prev) => prev.filter((s) => s.id !== sessionId));
    } catch (err) {
      setSessionsError(err instanceof ApiException ? err.message : 'Unable to revoke session.');
    } finally {
      setRevokingId(null);
    }
  };

  const handleRevokeAllSessions = async () => {
    setRevokingAll(true);
    setSessionsError('');
    try {
      await authApi.revokeOtherSessions();
      setShowRevokeAllModal(false);
      setSessions((prev) => prev.filter((s) => s.isCurrent));
    } catch (err) {
      setSessionsError(err instanceof ApiException ? err.message : 'Unable to revoke other sessions.');
    } finally {
      setRevokingAll(false);
    }
  };

  const copyText = async (text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedSecret(true);
      setTimeout(() => setCopiedSecret(false), 2000);
    } catch {
      // Clipboard API unavailable in non-HTTPS contexts
    }
  };

  return (
    <div className="container-fluid py-3 px-2 px-md-4" style={{ maxWidth: '1040px' }}>
      <div className="d-flex flex-wrap align-items-center justify-content-between gap-2 mb-4">
        <div>
          <h1 className="h4 fw-bold mb-1" style={{ color: 'var(--px-text-primary)' }}>
            Account Security &amp; Sessions
          </h1>
          <p className="text-muted mb-0" style={{ fontSize: '0.875rem' }}>
            Manage your password, TOTP two-factor authentication, backup recovery codes, and active sign-in sessions.
          </p>
        </div>
        <Link to="/" className="btn btn-sm btn-outline-secondary">
          Back to Workspace
        </Link>
      </div>

      <div className="row g-4">
        {/* Password Change Card */}
        <div className="col-12 col-lg-6">
          <section className="card border shadow-sm h-100" aria-labelledby="change-password-heading">
            <div className="card-body p-4">
              <div className="d-flex align-items-center gap-2 mb-3">
                <KeyRound size={18} style={{ color: 'var(--px-pine-primary)' }} />
                <h2 id="change-password-heading" className="h6 fw-bold mb-0">
                  Change Password
                </h2>
              </div>

              {pwError && (
                <div className="alert alert-danger py-2 small" role="alert">
                  {pwError}
                </div>
              )}
              {pwSuccess && (
                <div className="alert alert-success py-2 small d-flex align-items-center gap-2" role="status">
                  <CheckCircle2 size={16} />
                  <span>{pwSuccess}</span>
                </div>
              )}

              <form onSubmit={handleChangePassword} noValidate>
                <div className="mb-3">
                  <label htmlFor="sec-current-password" className="form-label small fw-semibold">
                    Current Password
                  </label>
                  <input
                    id="sec-current-password"
                    type="password"
                    className="form-control"
                    autoComplete="current-password"
                    value={currentPassword}
                    onChange={(e) => setCurrentPassword(e.target.value)}
                    required
                  />
                </div>

                <div className="mb-3">
                  <label htmlFor="sec-new-password" className="form-label small fw-semibold">
                    New Password
                  </label>
                  <input
                    id="sec-new-password"
                    type="password"
                    className="form-control"
                    autoComplete="new-password"
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    required
                  />
                </div>

                <div className="mb-3">
                  <label htmlFor="sec-confirm-password" className="form-label small fw-semibold">
                    Confirm New Password
                  </label>
                  <input
                    id="sec-confirm-password"
                    type="password"
                    className="form-control"
                    autoComplete="new-password"
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    required
                  />
                </div>

                <ul className="list-unstyled small mb-3" style={{ fontSize: '0.78rem' }}>
                  {PASSWORD_REQUIREMENTS.map((req) => {
                    const met = req.test(newPassword);
                    return (
                      <li key={req.id} className={met ? 'text-success fw-medium' : 'text-muted'}>
                        {met ? '✓ ' : '• '}
                        {req.label}
                      </li>
                    );
                  })}
                </ul>

                <button type="submit" className="btn btn-primary w-100" disabled={pwSaving}>
                  {pwSaving ? 'Updating Password...' : 'Update Password'}
                </button>
              </form>
            </div>
          </section>
        </div>

        {/* TOTP Two-Factor Authentication Card */}
        <div className="col-12 col-lg-6">
          <section className="card border shadow-sm h-100" aria-labelledby="mfa-heading">
            <div className="card-body p-4">
              <div className="d-flex align-items-center justify-content-between gap-2 mb-3">
                <div className="d-flex align-items-center gap-2">
                  {user?.mfaEnabled ? (
                    <ShieldCheck size={18} className="text-success" />
                  ) : (
                    <ShieldAlert size={18} className="text-warning" />
                  )}
                  <h2 id="mfa-heading" className="h6 fw-bold mb-0">
                    Two-Factor Authentication (TOTP)
                  </h2>
                </div>
                <span className={`badge ${user?.mfaEnabled ? 'bg-success-subtle text-success' : 'bg-warning-subtle text-dark'}`}>
                  {user?.mfaEnabled ? 'Enabled' : 'Not Enabled'}
                </span>
              </div>

              {mfaError && (
                <div className="alert alert-danger py-2 small" role="alert">
                  {mfaError}
                </div>
              )}
              {mfaSuccess && (
                <div className="alert alert-success py-2 small" role="status">
                  {mfaSuccess}
                </div>
              )}

              {!user?.mfaEnabled && !mfaEnrollment && (
                <div>
                  <p className="text-muted small mb-3">
                    Protect your ProcureX account with a 6-digit authenticator code (Google Authenticator, 1Password, Authy, or Microsoft Authenticator).
                  </p>
                  <button
                    type="button"
                    className="btn btn-primary"
                    onClick={handleStartMfaEnroll}
                    disabled={mfaBusy}
                  >
                    {mfaBusy ? 'Generating Secret...' : 'Enable Two-Factor Authentication'}
                  </button>
                </div>
              )}

              {mfaEnrollment && (
                <div>
                  <p className="small text-muted mb-2">
                    Add this setup key to your authenticator app, save your one-time recovery codes, then confirm with a 6-digit code.
                  </p>
                  <div className="p-2 rounded border bg-light mb-2 d-flex align-items-center justify-content-between gap-2">
                    <code className="small text-break">{mfaEnrollment.secretKey}</code>
                    <button
                      type="button"
                      className="btn btn-sm btn-outline-secondary d-inline-flex align-items-center gap-1"
                      onClick={() => copyText(mfaEnrollment.secretKey)}
                    >
                      <Copy size={13} />
                      <span>{copiedSecret ? 'Copied' : 'Copy'}</span>
                    </button>
                  </div>
                  <div className="small text-muted mb-3 text-break">
                    <code>{mfaEnrollment.otpAuthUrl}</code>
                  </div>

                  <div className="mb-3">
                    <div className="small fw-semibold mb-1">One-Time Backup Recovery Codes</div>
                    <div className="row g-1">
                      {mfaEnrollment.recoveryCodes.map((code) => (
                        <div key={code} className="col-6">
                          <code className="d-block px-2 py-1 rounded border bg-white text-center small">
                            {code}
                          </code>
                        </div>
                      ))}
                    </div>
                  </div>

                  <form onSubmit={handleConfirmMfa} className="d-flex gap-2 align-items-end">
                    <div className="flex-grow-1">
                      <label htmlFor="mfa-confirm-code" className="form-label small fw-semibold">
                        6-Digit Verification Code
                      </label>
                      <input
                        id="mfa-confirm-code"
                        type="text"
                        inputMode="numeric"
                        maxLength={6}
                        className="form-control"
                        placeholder="123456"
                        value={mfaConfirmCode}
                        onChange={(e) => setMfaConfirmCode(e.target.value)}
                      />
                    </div>
                    <button type="submit" className="btn btn-primary" disabled={mfaBusy}>
                      {mfaBusy ? 'Confirming...' : 'Confirm & Enable'}
                    </button>
                  </form>
                </div>
              )}

              {user?.mfaEnabled && (
                <div>
                  <p className="text-muted small mb-3">
                    TOTP two-factor authentication is active on your account. You can rotate backup recovery codes or disable MFA after confirming your current password.
                  </p>
                  <div className="d-flex flex-wrap gap-2">
                    <button
                      type="button"
                      className="btn btn-sm btn-outline-primary"
                      onClick={() => {
                        setMfaActionPassword('');
                        setMfaActionError('');
                        setShowRegenModal(true);
                      }}
                    >
                      Regenerate Recovery Codes
                    </button>
                    <button
                      type="button"
                      className="btn btn-sm btn-outline-danger"
                      onClick={() => {
                        setMfaActionPassword('');
                        setMfaActionError('');
                        setShowDisableMfaModal(true);
                      }}
                    >
                      Disable MFA
                    </button>
                  </div>

                  {regeneratedCodes && (
                    <div className="mt-3 p-3 rounded border bg-light">
                      <div className="small fw-semibold mb-2">New Backup Recovery Codes (shown once)</div>
                      <div className="row g-1">
                        {regeneratedCodes.map((code) => (
                          <div key={code} className="col-6">
                            <code className="d-block px-2 py-1 rounded border bg-white text-center small">
                              {code}
                            </code>
                          </div>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              )}
            </div>
          </section>
        </div>

        {/* Active Sessions Card */}
        <div className="col-12">
          <section className="card border shadow-sm" aria-labelledby="sessions-heading">
            <div className="card-body p-4">
              <div className="d-flex flex-wrap align-items-center justify-content-between gap-2 mb-3">
                <div className="d-flex align-items-center gap-2">
                  <Laptop size={18} style={{ color: 'var(--px-pine-primary)' }} />
                  <h2 id="sessions-heading" className="h6 fw-bold mb-0">
                    Active Sign-In Sessions
                  </h2>
                </div>
                <div className="d-flex gap-2">
                  <button
                    type="button"
                    className="btn btn-sm btn-outline-secondary d-inline-flex align-items-center gap-1"
                    onClick={loadSessions}
                    disabled={sessionsLoading}
                  >
                    <RefreshCw size={14} />
                    <span>Refresh</span>
                  </button>
                  <button
                    type="button"
                    className="btn btn-sm btn-outline-danger"
                    onClick={() => setShowRevokeAllModal(true)}
                    disabled={sessions.filter((s) => !s.isCurrent).length === 0}
                  >
                    Revoke Other Sessions
                  </button>
                </div>
              </div>

              {sessionsError && (
                <div className="alert alert-danger py-2 small d-flex align-items-center justify-content-between" role="alert">
                  <span>{sessionsError}</span>
                  <button type="button" className="btn btn-sm btn-outline-danger" onClick={loadSessions}>
                    Retry
                  </button>
                </div>
              )}

              {sessionsLoading ? (
                <div className="text-muted small py-3">Loading active sessions...</div>
              ) : sessions.length === 0 ? (
                <div className="text-muted small py-3">No active sessions found.</div>
              ) : (
                <div className="table-responsive">
                  <table className="table table-sm align-middle mb-0">
                    <thead>
                      <tr>
                        <th>Device / User Agent</th>
                        <th>IP Address</th>
                        <th>Last Activity</th>
                        <th>Expires</th>
                        <th className="text-end">Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {sessions.map((session) => (
                        <tr key={session.id}>
                          <td className="small">
                            <span className="fw-medium">{session.userAgent || 'Browser session'}</span>
                            {session.isCurrent && (
                              <span className="badge bg-success-subtle text-success ms-2">Current</span>
                            )}
                          </td>
                          <td className="small text-muted">{session.ipAddress || '—'}</td>
                          <td className="small text-muted">
                            {session.lastActivityAt ? new Date(session.lastActivityAt).toLocaleString() : '—'}
                          </td>
                          <td className="small text-muted">
                            {session.expiresAt ? new Date(session.expiresAt).toLocaleString() : '—'}
                          </td>
                          <td className="text-end">
                            <button
                              type="button"
                              className="btn btn-sm btn-outline-danger d-inline-flex align-items-center gap-1"
                              onClick={() => handleRevokeSession(session.id)}
                              disabled={revokingId === session.id}
                            >
                              <Trash2 size={13} />
                              <span>{revokingId === session.id ? 'Revoking...' : 'Revoke'}</span>
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>
        </div>
      </div>

      {/* Disable MFA Modal */}
      <ModalDialog
        isOpen={showDisableMfaModal}
        title="Disable Two-Factor Authentication"
        onClose={() => setShowDisableMfaModal(false)}
      >
        <form onSubmit={handleDisableMfa}>
          <p className="small text-muted">
            Confirm your current password to disable TOTP two-factor authentication.
          </p>
          {mfaActionError && (
            <div className="alert alert-danger py-2 small" role="alert">
              {mfaActionError}
            </div>
          )}
          <div className="mb-3">
            <label htmlFor="disable-mfa-pw" className="form-label small fw-semibold">
              Current Password
            </label>
            <input
              id="disable-mfa-pw"
              type="password"
              className="form-control"
              value={mfaActionPassword}
              onChange={(e) => setMfaActionPassword(e.target.value)}
              required
            />
          </div>
          <div className="d-flex justify-content-end gap-2">
            <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => setShowDisableMfaModal(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-sm btn-danger" disabled={mfaBusy}>
              {mfaBusy ? 'Disabling...' : 'Disable MFA'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Regenerate Recovery Codes Modal */}
      <ModalDialog
        isOpen={showRegenModal}
        title="Regenerate MFA Recovery Codes"
        onClose={() => setShowRegenModal(false)}
      >
        <form onSubmit={handleRegenerateCodes}>
          <p className="small text-muted">
            Regenerating codes invalidates all previous backup codes. Enter your current password to continue.
          </p>
          {mfaActionError && (
            <div className="alert alert-danger py-2 small" role="alert">
              {mfaActionError}
            </div>
          )}
          <div className="mb-3">
            <label htmlFor="regen-mfa-pw" className="form-label small fw-semibold">
              Current Password
            </label>
            <input
              id="regen-mfa-pw"
              type="password"
              className="form-control"
              value={mfaActionPassword}
              onChange={(e) => setMfaActionPassword(e.target.value)}
              required
            />
          </div>
          <div className="d-flex justify-content-end gap-2">
            <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => setShowRegenModal(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-sm btn-primary" disabled={mfaBusy}>
              {mfaBusy ? 'Generating...' : 'Regenerate Codes'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Revoke Other Sessions Modal */}
      <ModalDialog
        isOpen={showRevokeAllModal}
        title="Revoke Other Active Sessions"
        onClose={() => setShowRevokeAllModal(false)}
      >
        <p className="small text-muted">
          This signs out all other devices and browser sessions while keeping your current session active.
        </p>
        <div className="d-flex justify-content-end gap-2">
          <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => setShowRevokeAllModal(false)}>
            Cancel
          </button>
          <button type="button" className="btn btn-sm btn-danger" onClick={handleRevokeAllSessions} disabled={revokingAll}>
            {revokingAll ? 'Revoking…' : 'Revoke Other Sessions'}
          </button>
        </div>
      </ModalDialog>
    </div>
  );
};
