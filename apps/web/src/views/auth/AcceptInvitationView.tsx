import React, { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { authApi } from '../../api/authApi';
import { AlertCircle, ArrowLeft, CheckCircle2, Eye, EyeOff, Lock, UserCheck } from 'lucide-react';
import {
  getSafeTokenErrorMessage,
  PASSWORD_POLICY_GUIDANCE,
  validatePasswordPolicy,
} from './authValidation';

export const AcceptInvitationView: React.FC = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const token = (searchParams.get('token') || '').trim();
  const hasToken = token.length > 0;

  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState(false);
  const [loading, setLoading] = useState(false);
  const submittingRef = useRef(false);

  useEffect(() => {
    if (!success) return;
    const timer = window.setTimeout(() => navigate('/login'), 2200);
    return () => window.clearTimeout(timer);
  }, [success, navigate]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (submittingRef.current || loading) return;

    if (!hasToken) {
      setError('Invitation token is missing. Please open the complete invitation link or request a new invite.');
      return;
    }

    if (!firstName.trim() || !lastName.trim()) {
      setError('First name and last name are required.');
      return;
    }

    const policyError = validatePasswordPolicy(password);
    if (policyError) {
      setError(policyError);
      return;
    }

    if (password !== confirmPassword) {
      setError('Passwords do not match.');
      return;
    }

    submittingRef.current = true;
    setError(null);
    setLoading(true);

    try {
      await authApi.acceptInvitation(token, firstName.trim(), lastName.trim(), password);
      setSuccess(true);
    } catch (err: unknown) {
      setError(getSafeTokenErrorMessage(err, 'invitation', token));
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
          maxWidth: '460px',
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
              <UserCheck size={28} aria-hidden="true" />
            </div>
            <h1 className="h4 fw-bold text-dark mb-1">Accept User Invitation</h1>
            <p className="text-secondary small mb-0">
              Complete your profile and credentials to activate your organization account
            </p>
          </div>

          {!hasToken ? (
            <div className="text-center">
              <div className="alert alert-danger d-flex align-items-start gap-2 py-2 px-3 small text-start mb-4" role="alert">
                <AlertCircle size={18} className="flex-shrink-0 mt-1" aria-hidden="true" />
                <div>
                  Missing invitation token. Please open the full invitation link from your email or contact your administrator.
                </div>
              </div>
              <Link to="/login" className="btn btn-primary w-100 fw-semibold">
                Return to Sign In
              </Link>
            </div>
          ) : success ? (
            <div className="text-center">
              <div
                className="d-inline-flex align-items-center justify-content-center p-3 rounded-circle mb-3"
                style={{ background: 'var(--px-success-bg, #E3F1E9)', color: 'var(--px-success, #1E6643)' }}
              >
                <CheckCircle2 size={32} aria-hidden="true" />
              </div>
              <p className="fw-bold mb-1" role="status" style={{ color: 'var(--px-success, #1E6643)' }}>
                Account activated successfully!
              </p>
              <p className="text-secondary small mb-4">Redirecting you to sign in...</p>
              <Link to="/login" className="btn btn-primary w-100 fw-semibold">
                Proceed to Sign In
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

              <form onSubmit={handleSubmit} noValidate>
                <div className="row g-2 mb-3">
                  <div className="col-12 col-sm-6">
                    <label className="form-label small fw-semibold text-secondary" htmlFor="inviteFirstName">
                      First Name
                    </label>
                    <input
                      id="inviteFirstName"
                      type="text"
                      autoComplete="given-name"
                      className="form-control"
                      value={firstName}
                      onChange={(e) => setFirstName(e.target.value)}
                      disabled={loading}
                      required
                    />
                  </div>
                  <div className="col-12 col-sm-6">
                    <label className="form-label small fw-semibold text-secondary" htmlFor="inviteLastName">
                      Last Name
                    </label>
                    <input
                      id="inviteLastName"
                      type="text"
                      autoComplete="family-name"
                      className="form-control"
                      value={lastName}
                      onChange={(e) => setLastName(e.target.value)}
                      disabled={loading}
                      required
                    />
                  </div>
                </div>

                <div className="mb-3">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="invitePassword">
                    Create Password
                  </label>
                  <div className="input-group">
                    <span className="input-group-text bg-white border-end-0 text-muted">
                      <Lock size={16} aria-hidden="true" />
                    </span>
                    <input
                      id="invitePassword"
                      type={showPassword ? 'text' : 'password'}
                      autoComplete="new-password"
                      className="form-control border-start-0 border-end-0"
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      disabled={loading}
                      required
                      minLength={12}
                      placeholder="Minimum 12 characters"
                    />
                    <button
                      type="button"
                      className="btn border border-start-0 bg-white text-secondary px-3"
                      onClick={() => setShowPassword((prev) => !prev)}
                      aria-label={showPassword ? 'Hide password' : 'Show password'}
                      aria-pressed={showPassword}
                      disabled={loading}
                    >
                      {showPassword ? <EyeOff size={16} aria-hidden="true" /> : <Eye size={16} aria-hidden="true" />}
                    </button>
                  </div>
                  <div className="form-text small">{PASSWORD_POLICY_GUIDANCE}</div>
                </div>

                <div className="mb-4">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="inviteConfirmPassword">
                    Confirm Password
                  </label>
                  <div className="input-group">
                    <span className="input-group-text bg-white border-end-0 text-muted">
                      <Lock size={16} aria-hidden="true" />
                    </span>
                    <input
                      id="inviteConfirmPassword"
                      type={showConfirmPassword ? 'text' : 'password'}
                      autoComplete="new-password"
                      className="form-control border-start-0 border-end-0"
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      disabled={loading}
                      required
                      minLength={12}
                      placeholder="Re-enter your password"
                    />
                    <button
                      type="button"
                      className="btn border border-start-0 bg-white text-secondary px-3"
                      onClick={() => setShowConfirmPassword((prev) => !prev)}
                      aria-label={showConfirmPassword ? 'Hide confirmation password' : 'Show confirmation password'}
                      aria-pressed={showConfirmPassword}
                      disabled={loading}
                    >
                      {showConfirmPassword ? <EyeOff size={16} aria-hidden="true" /> : <Eye size={16} aria-hidden="true" />}
                    </button>
                  </div>
                </div>

                <button type="submit" className="btn btn-primary w-100 py-2 fw-semibold mb-3" disabled={loading} aria-busy={loading}>
                  {loading ? 'Activating Account...' : 'Complete Registration'}
                </button>

                <div className="text-center">
                  <Link to="/login" className="text-decoration-none text-secondary small d-inline-flex align-items-center gap-1">
                    <ArrowLeft size={14} aria-hidden="true" /> Back to Sign In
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
