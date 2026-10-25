import React, { useState } from 'react';
import { useSearchParams, useNavigate } from 'react-router-dom';
import { authApi } from '../../api/authApi';
import { UserCheck, AlertCircle, CheckCircle2 } from 'lucide-react';

export const AcceptInvitationView: React.FC = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const token = searchParams.get('token') || '';

  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState(false);
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (password.length < 12) {
      setError('Password must contain at least 12 characters');
      return;
    }

    setError(null);
    setLoading(true);

    try {
      await authApi.acceptInvitation(token, firstName, lastName, password);
      setSuccess(true);
      setTimeout(() => navigate('/login'), 2000);
    } catch (err: any) {
      setError(err.message || 'Invitation acceptance failed. Token may be invalid or expired.');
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
              <UserCheck className="text-primary" size={32} />
            </div>
            <h1 className="h4 fw-bold text-dark mb-1">Accept User Invitation</h1>
            <p className="text-muted small">Complete your user profile to join your procurement organization</p>
          </div>

          {error && (
            <div className="alert alert-danger d-flex align-items-center gap-2 py-2 small" role="alert">
              <AlertCircle size={18} className="flex-shrink-0" />
              <div>{error}</div>
            </div>
          )}

          {success ? (
            <div className="text-center">
              <div className="d-inline-flex align-items-center justify-content-center p-3 rounded-circle bg-success-subtle mb-3">
                <CheckCircle2 className="text-success" size={32} />
              </div>
              <p className="text-success fw-bold">Account created successfully!</p>
              <p className="text-muted small">Redirecting to login...</p>
            </div>
          ) : (
            <form onSubmit={handleSubmit}>
              <div className="row g-2 mb-3">
                <div className="col-6">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="inviteFirstName">
                    First Name
                  </label>
                  <input
                    id="inviteFirstName"
                    type="text"
                    className="form-control"
                    value={firstName}
                    onChange={(e) => setFirstName(e.target.value)}
                    required
                  />
                </div>
                <div className="col-6">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="inviteLastName">
                    Last Name
                  </label>
                  <input
                    id="inviteLastName"
                    type="text"
                    className="form-control"
                    value={lastName}
                    onChange={(e) => setLastName(e.target.value)}
                    required
                  />
                </div>
              </div>

              <div className="mb-4">
                <label className="form-label small fw-semibold text-secondary" htmlFor="invitePassword">
                  Create Password
                </label>
                <input
                  id="invitePassword"
                  type="password"
                  className="form-control"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  required
                  minLength={12}
                  placeholder="Min 12 characters"
                />
                <div className="form-text small">Must contain uppercase, lowercase, number, and special character.</div>
              </div>

              <button type="submit" className="btn btn-primary w-100 py-2 fw-semibold" disabled={loading}>
                {loading ? 'Activating Account...' : 'Complete Registration'}
              </button>
            </form>
          )}
        </div>
      </div>
    </div>
  );
};
