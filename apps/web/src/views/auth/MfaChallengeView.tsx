import React, { useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { AlertCircle, ArrowLeft, KeyRound, ShieldCheck } from 'lucide-react';
import { getSafeMfaErrorMessage } from './authValidation';

type ChallengeMode = 'totp' | 'recovery';

export const MfaChallengeView: React.FC = () => {
  const { verifyMfa } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  const state = (location.state as { challengeToken?: string; userId?: string; email?: string } | null) || null;
  const challengeToken = state?.challengeToken || state?.userId;
  const email = state?.email;

  const [mode, setMode] = useState<ChallengeMode>('totp');
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const submittingRef = useRef(false);

  const handleCodeChange = (raw: string) => {
    // Allow unrestricted paste of 6-digit OTPs (with spaces stripped) or recovery codes
    if (mode === 'totp') {
      const cleaned = raw.replace(/\s+/g, '');
      setCode(cleaned.slice(0, 12));
    } else {
      setCode(raw.trimStart().slice(0, 24));
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (submittingRef.current || loading) return;

    if (!challengeToken) {
      navigate('/login');
      return;
    }

    const sanitized = code.trim();
    if (!sanitized) {
      setError('Please enter your verification or recovery code.');
      return;
    }

    submittingRef.current = true;
    setError(null);
    setLoading(true);

    try {
      await verifyMfa(challengeToken, sanitized);
      navigate('/requisitions');
    } catch (err: unknown) {
      setError(getSafeMfaErrorMessage(err));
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
      }}
    >
      <div
        className="card border-0"
        style={{
          maxWidth: '440px',
          width: '100%',
          borderRadius: '16px',
          background: 'rgba(251, 250, 247, 0.92)',
          backdropFilter: 'blur(20px)',
          WebkitBackdropFilter: 'blur(20px)',
          boxShadow: '0 24px 48px -12px rgba(32, 35, 31, 0.08), 0 4px 12px -2px rgba(32, 35, 31, 0.04)',
        }}
      >
        <div className="card-body p-4 p-sm-5">
          <div className="text-center mb-4">
            <div
              className="d-inline-flex align-items-center justify-content-center p-3 rounded-circle mb-3"
              style={{ background: 'var(--px-success-bg, #E3F1E9)', color: 'var(--px-success, #1E6643)' }}
            >
              <ShieldCheck size={30} aria-hidden="true" />
            </div>
            <h1 className="h4 fw-bold text-dark mb-1">Two-Factor Authentication</h1>
            <p className="text-secondary small mb-0">
              Verify access for <strong className="text-dark">{email || 'your account'}</strong>
            </p>
          </div>

          {!challengeToken ? (
            <div className="text-center">
              <div className="alert alert-danger d-flex align-items-start gap-2 py-2 px-3 small text-start mb-4" role="alert">
                <AlertCircle size={18} className="flex-shrink-0 mt-1" aria-hidden="true" />
                <div>Your multi-factor challenge session is missing or expired. Please sign in again.</div>
              </div>
              <Link to="/login" className="btn btn-primary w-100 fw-semibold">
                Return to Sign In
              </Link>
            </div>
          ) : (
            <>
              {error && (
                <div className="alert alert-danger d-flex align-items-start gap-2 py-2 px-3 small mb-3" role="alert" aria-live="assertive">
                  <AlertCircle size={18} className="flex-shrink-0 mt-1" aria-hidden="true" />
                  <div>{error}</div>
                </div>
              )}

              <div className="btn-group w-100 mb-3" role="group" aria-label="Verification code method">
                <button
                  type="button"
                  className={`btn btn-sm ${mode === 'totp' ? 'btn-primary' : 'btn-secondary'}`}
                  aria-pressed={mode === 'totp'}
                  disabled={loading}
                  onClick={() => {
                    setMode('totp');
                    setCode('');
                    setError(null);
                  }}
                >
                  Authenticator Code
                </button>
                <button
                  type="button"
                  className={`btn btn-sm ${mode === 'recovery' ? 'btn-primary' : 'btn-secondary'}`}
                  aria-pressed={mode === 'recovery'}
                  disabled={loading}
                  onClick={() => {
                    setMode('recovery');
                    setCode('');
                    setError(null);
                  }}
                >
                  Recovery Code
                </button>
              </div>

              <form onSubmit={handleSubmit} noValidate>
                <div className="mb-4">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="mfaCode">
                    {mode === 'totp' ? '6-Digit Authenticator Code' : 'Single-Use Backup Recovery Code'}
                  </label>
                  <div className="input-group">
                    <span className="input-group-text bg-white border-end-0 text-muted">
                      <KeyRound size={16} aria-hidden="true" />
                    </span>
                    <input
                      id="mfaCode"
                      type="text"
                      inputMode={mode === 'totp' ? 'numeric' : 'text'}
                      autoComplete="one-time-code"
                      className="form-control text-center fs-5 fw-bold tracking-widest border-start-0"
                      placeholder={mode === 'totp' ? '123456' : 'XXXX-XXXX'}
                      maxLength={mode === 'totp' ? 12 : 24}
                      value={code}
                      onChange={(e) => handleCodeChange(e.target.value)}
                      disabled={loading}
                      required
                      autoFocus
                    />
                  </div>
                  <div className="form-text small">
                    {mode === 'totp'
                      ? 'Enter or paste the 6-digit code from your authenticator app.'
                      : 'Enter a single-use backup recovery code issued during MFA setup.'}
                  </div>
                </div>

                <button type="submit" className="btn btn-primary w-100 py-2 fw-semibold mb-3" disabled={loading} aria-busy={loading}>
                  {loading ? (
                    <>
                      <span className="spinner-border spinner-border-sm me-2" role="status" aria-hidden="true" />
                      Verifying...
                    </>
                  ) : (
                    'Verify & Proceed'
                  )}
                </button>

                <div className="text-center">
                  <Link to="/login" className="text-decoration-none text-secondary small d-inline-flex align-items-center gap-1">
                    <ArrowLeft size={14} aria-hidden="true" /> Return to Sign In
                  </Link>
                </div>
              </form>
            </>
          )}
        </div>
      </div>
    </div>
  );
};
