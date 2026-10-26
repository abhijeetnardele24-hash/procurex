import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { Layers, AlertCircle, Lock, Mail } from 'lucide-react';

const DEMO_ACCOUNTS = [
  { label: 'Administrator', email: 'admin@procurex.io', role: 'ADMINISTRATOR' },
  { label: 'Requester', email: 'requester@procurex.io', role: 'REQUESTER' },
  { label: 'Approver', email: 'approver@procurex.io', role: 'APPROVER' },
  { label: 'Procurement Manager', email: 'manager@procurex.io', role: 'PROCUREMENT_MANAGER' },
  { label: 'Vendor', email: 'vendor@apexsupplies.com', role: 'VENDOR_USER' },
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
    <div className="d-flex align-items-center justify-content-center min-vh-100 bg-light p-3">
      <div className="card shadow-sm border-0" style={{ maxWidth: '440px', width: '100%', borderRadius: '12px' }}>
        <div className="card-body p-4 p-sm-5">
          <div className="text-center mb-4">
            <div className="d-inline-flex align-items-center justify-content-center p-3 rounded-circle bg-primary-subtle mb-3">
              <Layers className="text-primary" size={32} />
            </div>
            <h1 className="h4 fw-bold text-dark mb-1">ProcureX Enterprise</h1>
            <p className="text-muted small">Sign in to your procurement control desk</p>
          </div>

          {error && (
            <div className="alert alert-danger d-flex align-items-center gap-2 py-2 small" role="alert">
              <AlertCircle size={18} className="flex-shrink-0" />
              <div>{error}</div>
            </div>
          )}

          <form onSubmit={handleSubmit}>
            <div className="mb-3">
              <label className="form-label small fw-semibold text-secondary" htmlFor="loginEmail">
                Corporate Email Address
              </label>
              <div className="input-group">
                <span className="input-group-text bg-white border-end-0 text-muted">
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
                />
              </div>
            </div>

            <div className="mb-3">
              <div className="d-flex justify-content-between align-items-center">
                <label className="form-label small fw-semibold text-secondary" htmlFor="loginPassword">
                  Password
                </label>
                <Link to="/auth/forgot-password" className="small text-decoration-none text-primary">
                  Forgot password?
                </Link>
              </div>
              <div className="input-group">
                <span className="input-group-text bg-white border-end-0 text-muted">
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
                />
              </div>
            </div>

            <button type="submit" className="btn btn-primary w-100 py-2 fw-semibold mt-2" disabled={loading} id="btn-login-submit">
              {loading ? (
                <>
                  <span className="spinner-border spinner-border-sm me-2" role="status" />
                  Authenticating...
                </>
              ) : (
                'Sign In'
              )}
            </button>
          </form>

          {/* Quick Demo Credentials for Local / Evaluation environments */}
          <div className="mt-4 p-3 bg-body-tertiary rounded-3 border" style={{ fontSize: '0.8rem' }}>
            <div className="d-flex align-items-center justify-content-between mb-2">
              <span className="fw-semibold text-uppercase text-secondary" style={{ fontSize: '0.68rem', letterSpacing: '0.04em' }}>
                Development Demo Personas
              </span>
              <span className="badge bg-warning-subtle text-warning-emphasis border border-warning-subtle" style={{ fontSize: '0.65rem' }}>
                Non-Production
              </span>
            </div>
            <p className="text-muted mb-2" style={{ fontSize: '0.75rem' }}>
              Select a persona to auto-fill credentials:
            </p>
            <div className="d-flex flex-wrap gap-1 mb-2">
              {DEMO_ACCOUNTS.map((acc) => (
                <button
                  key={acc.email}
                  type="button"
                  id={`btn-demo-${acc.role.toLowerCase()}`}
                  onClick={() => fillDemoAccount(acc.email)}
                  className="btn btn-sm btn-outline-secondary py-1 px-2 text-start"
                  style={{ fontSize: '0.72rem', borderRadius: '4px' }}
                  title={`Fill ${acc.label} (${acc.email})`}
                >
                  {acc.label}
                </button>
              ))}
            </div>
            <div className="text-muted" style={{ fontSize: '0.7rem' }}>
              Demo Password: <code>{DEMO_PASSWORD}</code>
            </div>
          </div>

          <div className="mt-4 pt-3 border-top text-center text-muted small">
            Protected by enterprise MFA, Argon2id encryption & tenant isolation.
          </div>
        </div>
      </div>
    </div>
  );
};
