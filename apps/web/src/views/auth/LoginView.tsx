import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { Layers, AlertCircle, Lock, Mail } from 'lucide-react';

const DEMO_ACCOUNTS = [
  { id: 'btn-demo-admin', label: 'Administrator', email: 'admin@procurex.io', role: 'ADMINISTRATOR' },
  { id: 'btn-demo-requester', label: 'Requester', email: 'requester@procurex.io', role: 'REQUESTER' },
  { id: 'btn-demo-approver', label: 'Approver', email: 'approver@procurex.io', role: 'APPROVER' },
  { id: 'btn-demo-manager', label: 'Procurement Manager', email: 'manager@procurex.io', role: 'PROCUREMENT_MANAGER' },
  { id: 'btn-demo-vendor', label: 'Vendor', email: 'vendor@apexsupplies.com', role: 'VENDOR_USER' },
];
const DEMO_PASSWORD = 'Demo@ProcureX2026!';

export const LoginView: React.FC = () => {
  const { login } = useAuth();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const fillDemoAccount = (demoEmail: string) => {
    setEmail(demoEmail);
    setPassword(DEMO_PASSWORD);
    setError(null);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);

    try {
      const res = await login(email, password);
      if (res.mfaRequired) {
        navigate('/auth/mfa', { state: { userId: res.userId, email } });
      } else if (res.roles?.includes('VENDOR_USER') && !res.roles?.includes('ADMINISTRATOR')) {
        navigate('/vendors');
      } else {
        navigate('/requisitions');
      }
    } catch (err: any) {
      setError(err.message || 'Authentication failed. Please verify credentials.');
    } finally {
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
          background: 'rgba(251, 250, 247, 0.88)',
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
              <Layers size={28} />
            </div>
            <h1 className="h4 fw-bold mb-1" style={{ color: 'var(--px-ink-primary, #20231F)', letterSpacing: '-0.02em' }}>
              ProcureX Enterprise
            </h1>
            <p className="text-secondary small mb-0" style={{ fontSize: '0.84rem' }}>
              Procurement Control Desk & Compliance Portal
            </p>
          </div>

          {error && (
            <div
              className="alert d-flex align-items-center gap-2 py-2 px-3 small mb-4"
              role="alert"
              style={{
                background: 'var(--px-danger-bg, #F7E5E2)',
                color: 'var(--px-danger, #A83B35)',
                border: '1px solid rgba(168, 59, 53, 0.25)',
                borderRadius: '8px',
              }}
            >
              <AlertCircle size={18} className="flex-shrink-0" />
              <div>{error}</div>
            </div>
          )}

          <form onSubmit={handleSubmit}>
            <div className="mb-3">
              <label
                className="form-label small fw-semibold mb-1"
                htmlFor="loginEmail"
                style={{ color: 'var(--px-ink-primary, #20231F)', fontSize: '0.8125rem' }}
              >
                Corporate Email Address
              </label>
              <div className="input-group">
                <span
                  className="input-group-text border-end-0 text-muted"
                  style={{ background: '#FFFFFF', borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))', borderTopLeftRadius: '8px', borderBottomLeftRadius: '8px' }}
                >
                  <Mail size={16} />
                </span>
                <input
                  id="loginEmail"
                  type="email"
                  className="form-control border-start-0"
                  placeholder="name@company.com"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  required
                  autoFocus
                  style={{
                    height: '42px',
                    borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))',
                    borderTopRightRadius: '8px',
                    borderBottomRightRadius: '8px',
                    fontSize: '0.875rem',
                  }}
                />
              </div>
            </div>

            <div className="mb-4">
              <div className="d-flex justify-content-between align-items-center mb-1">
                <label
                  className="form-label small fw-semibold mb-0"
                  htmlFor="loginPassword"
                  style={{ color: 'var(--px-ink-primary, #20231F)', fontSize: '0.8125rem' }}
                >
                  Password
                </label>
                <Link
                  to="/auth/forgot-password"
                  className="small text-decoration-none"
                  style={{ color: 'var(--px-lapis-primary, #3559A8)', fontSize: '0.8rem', fontWeight: 500 }}
                >
                  Forgot password?
                </Link>
              </div>
              <div className="input-group">
                <span
                  className="input-group-text border-end-0 text-muted"
                  style={{ background: '#FFFFFF', borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))', borderTopLeftRadius: '8px', borderBottomLeftRadius: '8px' }}
                >
                  <Lock size={16} />
                </span>
                <input
                  id="loginPassword"
                  type="password"
                  className="form-control border-start-0"
                  placeholder="••••••••••••"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  required
                  style={{
                    height: '42px',
                    borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))',
                    borderTopRightRadius: '8px',
                    borderBottomRightRadius: '8px',
                    fontSize: '0.875rem',
                  }}
                />
              </div>
            </div>

            <button
              type="submit"
              className="btn btn-px btn-px-primary btn-px-lg w-100 fw-semibold shadow-sm"
              disabled={loading}
              id="btn-login-submit"
              style={{ height: '44px', borderRadius: '8px', fontSize: '0.92rem' }}
            >
              {loading ? (
                <>
                  <span className="spinner-border spinner-border-sm me-2" role="status" />
                  Authenticating...
                </>
              ) : (
                'Sign In to ProcureX'
              )}
            </button>
          </form>

          {/* Quick Demo Credentials for Local / Evaluation environments */}
          <div
            className="mt-4 p-3 rounded-3"
            style={{
              fontSize: '0.8rem',
              background: 'rgba(234, 227, 215, 0.35)',
              border: '1px solid var(--px-border, rgba(51, 55, 49, 0.14))',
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
                  color: 'var(--px-warning, #9A650B)',
                  border: '1px solid rgba(154, 101, 11, 0.25)',
                  fontSize: '0.65rem',
                }}
              >
                Non-Production
              </span>
            </div>
            <p className="text-secondary mb-2" style={{ fontSize: '0.76rem' }}>
              Select a persona to auto-fill development credentials:
            </p>
            <div className="d-flex flex-wrap gap-1 mb-2">
              {DEMO_ACCOUNTS.map((acc) => (
                <button
                  key={acc.email}
                  type="button"
                  id={acc.id}
                  onClick={() => fillDemoAccount(acc.email)}
                  className="btn btn-sm py-1 px-2 text-start d-inline-flex align-items-center gap-1"
                  style={{
                    fontSize: '0.74rem',
                    borderRadius: '6px',
                    background: '#FFFFFF',
                    border: '1px solid var(--px-border, rgba(51, 55, 49, 0.16))',
                    color: 'var(--px-ink-primary, #20231F)',
                    fontWeight: 500,
                  }}
                  title={`Fill ${acc.label} (${acc.email})`}
                >
                  <span
                    style={{
                      width: '6px',
                      height: '6px',
                      borderRadius: '50%',
                      background: 'var(--px-pine-primary, #195C4A)',
                      display: 'inline-block',
                    }}
                  />
                  {acc.label}
                </button>
              ))}
            </div>
            <div className="text-secondary" style={{ fontSize: '0.72rem' }}>
              Demo Password: <code style={{ color: 'var(--px-pine-primary, #195C4A)', fontWeight: 600 }}>{DEMO_PASSWORD}</code>
            </div>
          </div>

          <div
            className="mt-4 pt-3 border-top text-center text-muted small"
            style={{ fontSize: '0.75rem', borderColor: 'var(--px-border, rgba(51, 55, 49, 0.1))' }}
          >
            Protected by enterprise MFA, Argon2id encryption & tenant isolation.
          </div>
        </div>
      </div>
    </div>
  );
};
