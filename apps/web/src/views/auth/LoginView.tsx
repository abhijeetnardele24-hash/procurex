import React, { useRef, useState } from 'react';
import { useNavigate, Link, useSearchParams } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { Layers, AlertCircle, Lock, Mail, Eye, EyeOff } from 'lucide-react';
import { getSafeLoginErrorMessage } from './authValidation';

// Only enabled when explicitly configured in development/E2E build environments.
// Production builds leave VITE_ENABLE_DEMO_LOGIN unset so Vite dead-code eliminates demo fixtures.
const DEMO_ACCOUNTS =
  import.meta.env.VITE_ENABLE_DEMO_LOGIN === 'true'
    ? [
        { id: 'btn-demo-admin', label: 'Procurement Administrator', email: 'admin@procurex.io', role: 'ADMINISTRATOR' },
        { id: 'btn-demo-requester', label: 'Requester', email: 'requester@procurex.io', role: 'REQUESTER' },
        { id: 'btn-demo-approver', label: 'Approver', email: 'approver@procurex.io', role: 'APPROVER' },
        { id: 'btn-demo-vendor', label: 'Vendor User', email: 'vendor@apexsupplies.com', role: 'VENDOR_USER' },
      ]
    : [];
const DEV_EVALUATION_SECRET = import.meta.env.VITE_ENABLE_DEMO_LOGIN === 'true' ? 'Demo@ProcureX2026!' : '';

export const LoginView: React.FC = () => {
  const { login, sessionExpired } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const isSessionExpiredNotice = sessionExpired || searchParams.get('expired') === '1';

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const submittingRef = useRef(false);

  const fillDemoAccount = (demoEmail: string) => {
    if (import.meta.env.VITE_ENABLE_DEMO_LOGIN !== 'true') return;
    setEmail(demoEmail);
    setPassword(DEV_EVALUATION_SECRET);
    setError(null);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (submittingRef.current || loading) {
      return;
    }

    const trimmedEmail = email.trim();
    if (!trimmedEmail || !password) {
      setError('Please enter both your email address and password.');
      return;
    }

    submittingRef.current = true;
    setError(null);
    setLoading(true);

    try {
      const res = await login(trimmedEmail, password);
      if (res.mfaRequired) {
        navigate('/mfa-challenge', { state: { challengeToken: res.challengeToken, userId: res.userId, email: trimmedEmail } });
      } else if (res.roles?.includes('VENDOR_USER') && !res.roles?.includes('ADMINISTRATOR')) {
        navigate('/vendors/my-scorecard');
      } else {
        navigate('/requisitions');
      }
    } catch (err: unknown) {
      setError(getSafeLoginErrorMessage(err));
    } finally {
      submittingRef.current = false;
      setLoading(false);
    }
  };

  return (
    <div
      className="d-flex align-items-center justify-content-center min-vh-100 p-3"
      style={{
        background: 'radial-gradient(ellipse at 50% 15%, rgba(25, 92, 74, 0.08) 0%, rgba(242, 238, 230, 0.9) 60%, #F2EEE6 100%)',
        minHeight: '100vh',
      }}
    >
      <div
        className="card border-0"
        style={{
          maxWidth: '460px',
          width: '100%',
          borderRadius: '16px',
          background: 'rgba(251, 250, 247, 0.92)',
          backdropFilter: 'blur(20px)',
          WebkitBackdropFilter: 'blur(20px)',
          border: '1px solid rgba(255, 255, 255, 0.75)',
          boxShadow: '0 24px 48px -12px rgba(32, 35, 31, 0.08), 0 4px 12px -2px rgba(32, 35, 31, 0.04)',
        }}
      >
        <div className="card-body p-4 p-sm-5">
          <div className="text-center mb-4">
            <div
              className="d-inline-flex align-items-center justify-content-center p-3 rounded-3 mb-3 shadow-sm"
              style={{
                background: 'linear-gradient(135deg, #195C4A 0%, #12483A 100%)',
                color: '#FFFFFF',
                width: '54px',
                height: '54px',
              }}
            >
              <Layers size={28} aria-hidden="true" />
            </div>
            <h1 className="h4 fw-bold mb-1" style={{ color: 'var(--px-ink-primary, #1F211D)', letterSpacing: '-0.02em' }}>
              ProcureX Enterprise
            </h1>
            <p className="text-secondary small mb-0" style={{ fontSize: '0.84rem' }}>
              Procurement Control Desk & Compliance Portal
            </p>
          </div>

          {isSessionExpiredNotice && !error && (
            <div
              className="alert d-flex align-items-start gap-2 py-2 px-3 small mb-4"
              role="status"
              style={{
                background: 'var(--px-warning-bg, #F8ECD1)',
                color: 'var(--px-warning, #5C3D06)',
                border: '1px solid rgba(92, 61, 6, 0.25)',
                borderRadius: '8px',
              }}
            >
              <AlertCircle size={18} className="flex-shrink-0 mt-1" aria-hidden="true" />
              <div>Your session has expired. Please sign in again to continue.</div>
            </div>
          )}

          {error && (
            <div
              className="alert d-flex align-items-start gap-2 py-2 px-3 small mb-4"
              role="alert"
              aria-live="assertive"
              style={{
                background: 'var(--px-danger-bg, #F8E7E5)',
                color: 'var(--px-danger, #9E332D)',
                border: '1px solid rgba(158, 51, 45, 0.25)',
                borderRadius: '8px',
              }}
            >
              <AlertCircle size={18} className="flex-shrink-0 mt-1" aria-hidden="true" />
              <div>{error}</div>
            </div>
          )}

          <form onSubmit={handleSubmit} noValidate>
            <div className="mb-3">
              <label
                className="form-label small fw-semibold mb-1"
                htmlFor="loginEmail"
                style={{ color: 'var(--px-ink-primary, #1F211D)', fontSize: '0.8125rem' }}
              >
                Corporate Email Address
              </label>
              <div className="input-group">
                <span
                  className="input-group-text border-end-0 text-muted"
                  style={{ background: '#FFFFFF', borderColor: 'var(--px-border-strong, rgba(78, 72, 61, 0.28))' }}
                >
                  <Mail size={16} aria-hidden="true" />
                </span>
                <input
                  id="loginEmail"
                  name="email"
                  type="email"
                  autoComplete="email"
                  className="form-control border-start-0"
                  placeholder="name@company.com"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  disabled={loading}
                  required
                  autoFocus
                  style={{
                    minHeight: '42px',
                    borderColor: 'var(--px-border-strong, rgba(78, 72, 61, 0.28))',
                    fontSize: '0.875rem',
                  }}
                />
              </div>
            </div>

            <div className="mb-4">
              <div className="d-flex justify-content-between align-items-center mb-1 gap-2 flex-wrap">
                <label
                  className="form-label small fw-semibold mb-0"
                  htmlFor="loginPassword"
                  style={{ color: 'var(--px-ink-primary, #1F211D)', fontSize: '0.8125rem' }}
                >
                  Password
                </label>
                <Link
                  to="/forgot-password"
                  className="small text-decoration-none"
                  style={{ color: 'var(--px-lapis-primary, #1A5288)', fontSize: '0.8rem', fontWeight: 500 }}
                >
                  Forgot password?
                </Link>
              </div>
              <div className="input-group">
                <span
                  className="input-group-text border-end-0 text-muted"
                  style={{ background: '#FFFFFF', borderColor: 'var(--px-border-strong, rgba(78, 72, 61, 0.28))' }}
                >
                  <Lock size={16} aria-hidden="true" />
                </span>
                <input
                  id="loginPassword"
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  className="form-control border-start-0 border-end-0"
                  placeholder="Enter your password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  disabled={loading}
                  required
                  style={{
                    minHeight: '42px',
                    borderColor: 'var(--px-border-strong, rgba(78, 72, 61, 0.28))',
                    fontSize: '0.875rem',
                  }}
                />
                <button
                  type="button"
                  className="btn border border-start-0 d-inline-flex align-items-center justify-content-center px-3 text-secondary"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  aria-pressed={showPassword}
                  disabled={loading}
                  style={{
                    background: '#FFFFFF',
                    borderColor: 'var(--px-border-strong, rgba(78, 72, 61, 0.28))',
                    minWidth: '44px',
                  }}
                >
                  {showPassword ? <EyeOff size={16} aria-hidden="true" /> : <Eye size={16} aria-hidden="true" />}
                </button>
              </div>
            </div>

            <button
              type="submit"
              className="btn btn-primary w-100 fw-semibold shadow-sm"
              disabled={loading}
              aria-busy={loading}
              id="btn-login-submit"
              style={{ minHeight: '44px', borderRadius: '8px', fontSize: '0.92rem' }}
            >
              {loading ? (
                <>
                  <span className="spinner-border spinner-border-sm me-2" role="status" aria-hidden="true" />
                  Signing In...
                </>
              ) : (
                'Sign In to ProcureX'
              )}
            </button>
          </form>

          {import.meta.env.VITE_ENABLE_DEMO_LOGIN === 'true' && (
            <div
              className="mt-4 p-3 rounded-3"
              data-testid="demo-login-panel"
              style={{
                fontSize: '0.8rem',
                background: 'rgba(234, 227, 215, 0.35)',
                border: '1px solid var(--px-border, rgba(78, 72, 61, 0.14))',
                borderRadius: '10px',
              }}
            >
              <div className="d-flex align-items-center justify-content-between mb-2">
                <span className="fw-semibold text-secondary" style={{ fontSize: '0.72rem', letterSpacing: '0.02em' }}>
                  Development Demo Personas
                </span>
                <span
                  className="badge px-2 py-1"
                  style={{
                    background: 'var(--px-warning-bg, #F8ECD1)',
                    color: '#5C3D06',
                    border: '1px solid rgba(92, 61, 6, 0.3)',
                    fontSize: '0.65rem',
                  }}
                >
                  Non-Production
                </span>
              </div>
              <p className="text-secondary mb-2" style={{ fontSize: '0.76rem' }}>
                Select a persona to populate local development credentials:
              </p>
              <div className="d-flex flex-wrap gap-1 mb-2">
                {DEMO_ACCOUNTS.map((acc) => (
                  <button
                    key={acc.email}
                    type="button"
                    id={acc.id}
                    disabled={loading}
                    onClick={() => fillDemoAccount(acc.email)}
                    className="btn btn-sm py-1 px-2 text-start d-inline-flex align-items-center gap-1"
                    style={{
                      fontSize: '0.74rem',
                      borderRadius: '6px',
                      background: '#FFFFFF',
                      border: '1px solid var(--px-border, rgba(78, 72, 61, 0.16))',
                      color: 'var(--px-ink-primary, #1F211D)',
                      fontWeight: 500,
                    }}
                    title={`Fill ${acc.label} (${acc.email})`}
                  >
                    <span
                      aria-hidden="true"
                      style={{
                        width: '6px',
                        height: '6px',
                        borderRadius: '50%',
                        background: 'var(--px-pine-primary, #273029)',
                        display: 'inline-block',
                      }}
                    />
                    {acc.label}
                  </button>
                ))}
              </div>
              <div className="text-secondary" style={{ fontSize: '0.72rem' }}>
                Dev Password: <code style={{ color: 'var(--px-pine-primary, #273029)', fontWeight: 600 }}>{DEV_EVALUATION_SECRET}</code>
              </div>
            </div>
          )}

          <div
            className="mt-4 pt-3 border-top text-center text-muted small"
            style={{ fontSize: '0.75rem', borderColor: 'var(--px-border, rgba(78, 72, 61, 0.14))' }}
          >
            Protected by enterprise MFA, Argon2id encryption & tenant isolation.
          </div>
        </div>
      </div>
    </div>
  );
};
