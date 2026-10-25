import React, { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { ShieldCheck, AlertCircle, KeyRound } from 'lucide-react';

export const MfaChallengeView: React.FC = () => {
  const { verifyMfa } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  const userId = location.state?.userId;
  const email = location.state?.email;

  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!userId) {
      navigate('/login');
      return;
    }

    setError(null);
    setLoading(true);

    try {
      await verifyMfa(userId, code);
      navigate('/requisitions');
    } catch (err: any) {
      setError(err.message || 'Verification failed. Please enter a valid TOTP or recovery code.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="d-flex align-items-center justify-content-center min-vh-100 bg-light p-3">
      <div className="card shadow-sm border-0" style={{ maxWidth: '420px', width: '100%', borderRadius: '12px' }}>
        <div className="card-body p-4 p-sm-5">
          <div className="text-center mb-4">
            <div className="d-inline-flex align-items-center justify-content-center p-3 rounded-circle bg-success-subtle mb-3">
              <ShieldCheck className="text-success" size={32} />
            </div>
            <h1 className="h4 fw-bold text-dark mb-1">Two-Factor Authentication</h1>
            <p className="text-muted small">
              Enter the 6-digit authenticator code or single-use recovery code for{' '}
              <strong className="text-dark">{email || 'your account'}</strong>
            </p>
          </div>

          {error && (
            <div className="alert alert-danger d-flex align-items-center gap-2 py-2 small" role="alert">
              <AlertCircle size={18} className="flex-shrink-0" />
              <div>{error}</div>
            </div>
          )}

          <form onSubmit={handleSubmit}>
            <div className="mb-4">
              <label className="form-label small fw-semibold text-secondary" htmlFor="mfaCode">
                Verification Code
              </label>
              <div className="input-group">
                <span className="input-group-text bg-white border-end-0 text-muted">
                  <KeyRound size={16} />
                </span>
                <input
                  id="mfaCode"
                  type="text"
                  className="form-control text-center fs-5 fw-bold tracking-widest border-start-0"
                  placeholder="123456"
                  maxLength={16}
                  value={code}
                  onChange={(e) => setCode(e.target.value)}
                  required
                  autoFocus
                />
              </div>
              <div className="form-text small">
                Supports RFC 6238 TOTP codes and single-use 8-character backup recovery codes.
              </div>
            </div>

            <button type="submit" className="btn btn-primary w-100 py-2 fw-semibold" disabled={loading}>
              {loading ? (
                <>
                  <span className="spinner-border spinner-border-sm me-2" role="status" />
                  Verifying...
                </>
              ) : (
                'Verify & Proceed'
              )}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
};
