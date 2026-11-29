import React, { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { authApi } from '../../api/authApi';
import { ApiException } from '../../api/client';
import { AlertCircle, ArrowLeft, CheckCircle2, Mail } from 'lucide-react';

export const ForgotPasswordView: React.FC = () => {
  const [email, setEmail] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const submittingRef = useRef(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (submittingRef.current || loading) return;

    const trimmedEmail = email.trim();
    if (!trimmedEmail || !trimmedEmail.includes('@')) {
      setError('Please enter a valid corporate email address.');
      return;
    }

    submittingRef.current = true;
    setError(null);
    setLoading(true);

    try {
      await authApi.forgotPassword(trimmedEmail);
      setSubmitted(true);
    } catch (err: unknown) {
      if (err instanceof ApiException && err.status === 429) {
        setError('Too many reset requests. Please wait a few minutes before trying again.');
      } else {
        setError('Unable to submit password reset request right now. Please try again shortly.');
      }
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
            <h1 className="h4 fw-bold text-dark mb-1">Reset Password</h1>
            <p className="text-secondary small mb-0">
              Enter your corporate email address to receive password reset instructions.
            </p>
          </div>

          {error && (
            <div className="alert alert-danger d-flex align-items-start gap-2 py-2 px-3 small mb-3" role="alert" aria-live="assertive">
              <AlertCircle size={18} className="flex-shrink-0 mt-1" aria-hidden="true" />
              <div>{error}</div>
            </div>
          )}

          {submitted ? (
            <div className="text-center">
              <div
                className="d-inline-flex align-items-center justify-content-center p-3 rounded-circle mb-3"
                style={{ background: 'var(--px-success-bg, #E3F1E9)', color: 'var(--px-success, #1E6643)' }}
              >
                <CheckCircle2 size={32} aria-hidden="true" />
              </div>
              <p className="text-dark fw-medium mb-4" role="status">
                If an active account matches that email address, password reset instructions have been dispatched.
              </p>
              <Link to="/login" className="btn btn-primary w-100 fw-semibold">
                Return to Sign In
              </Link>
            </div>
          ) : (
            <form onSubmit={handleSubmit} noValidate>
              <div className="mb-4">
                <label className="form-label small fw-semibold text-secondary" htmlFor="resetEmail">
                  Email Address
                </label>
                <div className="input-group">
                  <span className="input-group-text bg-white border-end-0 text-muted">
                    <Mail size={16} aria-hidden="true" />
                  </span>
                  <input
                    id="resetEmail"
                    type="email"
                    autoComplete="email"
                    className="form-control border-start-0"
                    placeholder="name@company.com"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    disabled={loading}
                    required
                    autoFocus
                  />
                </div>
              </div>

              <button type="submit" className="btn btn-primary w-100 py-2 fw-semibold mb-3" disabled={loading} aria-busy={loading}>
                {loading ? 'Sending...' : 'Send Reset Link'}
              </button>

              <div className="text-center">
                <Link to="/login" className="text-decoration-none text-secondary small d-inline-flex align-items-center gap-1">
                  <ArrowLeft size={14} aria-hidden="true" /> Back to Sign In
                </Link>
              </div>
            </form>
          )}
        </div>
      </div>
    </div>
  );
};
