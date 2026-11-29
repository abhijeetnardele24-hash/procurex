import React, { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { authApi } from '../../api/authApi';
import { AlertCircle, ArrowLeft, CheckCircle2, Eye, EyeOff, Lock } from 'lucide-react';
import {
  getSafeTokenErrorMessage,
  PASSWORD_POLICY_GUIDANCE,
  validatePasswordPolicy,
} from './authValidation';

export const ResetPasswordView: React.FC = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const token = (searchParams.get('token') || '').trim();
  const hasToken = token.length > 0;

  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showNewPassword, setShowNewPassword] = useState(false);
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
      setError('Password reset token is missing. Please request a new password reset link.');
      return;
    }

    const policyError = validatePasswordPolicy(newPassword);
    if (policyError) {
      setError(policyError);
      return;
    }

    if (newPassword !== confirmPassword) {
      setError('Passwords do not match.');
      return;
    }

    submittingRef.current = true;
    setError(null);
    setLoading(true);

    try {
      await authApi.resetPassword(token, newPassword);
      setSuccess(true);
    } catch (err: unknown) {
      setError(getSafeTokenErrorMessage(err, 'reset', token));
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
            <h1 className="h4 fw-bold text-dark mb-1">Set New Password</h1>
            <p className="text-secondary small mb-0">{PASSWORD_POLICY_GUIDANCE}</p>
          </div>

          {!hasToken ? (
            <div className="text-center">
              <div className="alert alert-danger d-flex align-items-start gap-2 py-2 px-3 small text-start mb-4" role="alert">
                <AlertCircle size={18} className="flex-shrink-0 mt-1" aria-hidden="true" />
                <div>
                  Reset token is missing or invalid. Please request a fresh password reset link.
                </div>
              </div>
              <Link to="/forgot-password" className="btn btn-primary w-100 fw-semibold mb-2">
                Request New Reset Link
              </Link>
              <Link to="/login" className="btn btn-secondary w-100 fw-medium">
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
                Password updated successfully!
              </p>
              <p className="text-secondary small mb-4">Redirecting to sign in...</p>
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

              <form onSubmit={handleSubmit} noValidate>
                <div className="mb-3">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="newPass">
                    New Password
                  </label>
                  <div className="input-group">
                    <span className="input-group-text bg-white border-end-0 text-muted">
                      <Lock size={16} aria-hidden="true" />
                    </span>
                    <input
                      id="newPass"
                      type={showNewPassword ? 'text' : 'password'}
                      autoComplete="new-password"
                      className="form-control border-start-0 border-end-0"
                      value={newPassword}
                      onChange={(e) => setNewPassword(e.target.value)}
                      disabled={loading}
                      required
                      minLength={12}
                      placeholder="Minimum 12 characters"
                    />
                    <button
                      type="button"
                      className="btn border border-start-0 bg-white text-secondary px-3"
                      onClick={() => setShowNewPassword((prev) => !prev)}
                      aria-label={showNewPassword ? 'Hide new password' : 'Show new password'}
                      aria-pressed={showNewPassword}
                      disabled={loading}
                    >
                      {showNewPassword ? <EyeOff size={16} aria-hidden="true" /> : <Eye size={16} aria-hidden="true" />}
                    </button>
                  </div>
                </div>

                <div className="mb-4">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="confirmPass">
                    Confirm Password
                  </label>
                  <div className="input-group">
                    <span className="input-group-text bg-white border-end-0 text-muted">
                      <Lock size={16} aria-hidden="true" />
                    </span>
                    <input
                      id="confirmPass"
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
                  {loading ? 'Updating Password...' : 'Update Password'}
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
