import React from 'react';
import { useNavigate } from 'react-router-dom';
import { ShieldAlert, ArrowLeft, LogOut } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';

export const NotAuthorizedView: React.FC = () => {
  const navigate = useNavigate();
  const { user, logout } = useAuth();
  const isVendor = user?.roles?.includes('VENDOR_USER');

  const handleReturn = () => {
    if (isVendor) {
      navigate('/vendors');
    } else {
      navigate('/requisitions');
    }
  };

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div
      id="not-authorized-container"
      className="d-flex align-items-center justify-content-center p-4"
      style={{
        minHeight: 'calc(100vh - 120px)',
        background: 'transparent',
      }}
    >
      <div
        className="card border-0 text-center"
        style={{
          maxWidth: '520px',
          width: '100%',
          background: 'rgba(251, 250, 247, 0.95)',
          backdropFilter: 'blur(16px)',
          WebkitBackdropFilter: 'blur(16px)',
          border: '1px solid rgba(51, 55, 49, 0.14)',
          borderRadius: '16px',
          boxShadow: '0 20px 40px -12px rgba(32, 35, 31, 0.08), 0 2px 8px rgba(32, 35, 31, 0.04)',
          padding: '2.5rem 2rem',
        }}
      >
        <div
          className="d-inline-flex align-items-center justify-content-center mx-auto mb-3 rounded-circle shadow-sm"
          style={{
            width: '64px',
            height: '64px',
            background: 'linear-gradient(135deg, rgba(168, 59, 53, 0.12) 0%, rgba(168, 59, 53, 0.04) 100%)',
            color: 'var(--px-danger, #A83B35)',
            border: '1px solid rgba(168, 59, 53, 0.2)',
          }}
        >
          <ShieldAlert size={32} />
        </div>

        <div className="mb-2">
          <span
            className="badge rounded-pill text-uppercase px-3 py-1"
            style={{
              fontSize: '0.72rem',
              letterSpacing: '0.05em',
              fontWeight: 700,
              background: 'var(--px-danger-bg, #F7E5E2)',
              color: 'var(--px-danger, #A83B35)',
              border: '1px solid rgba(168, 59, 53, 0.25)',
            }}
          >
            403 Forbidden
          </span>
        </div>

        <h2
          className="h4 fw-bold mb-2"
          style={{
            color: 'var(--px-ink-primary, #20231F)',
            letterSpacing: '-0.02em',
          }}
        >
          Access Restricted
        </h2>

        <p
          className="text-secondary small mb-4"
          style={{
            lineHeight: 1.6,
            color: 'var(--px-ink-muted, #565C52)',
            fontSize: '0.875rem',
          }}
        >
          Your authenticated role (
          <strong style={{ color: 'var(--px-ink-primary, #20231F)' }}>
            {user?.roles?.join(', ') || 'USER'}
          </strong>
          ) is not permitted to access this enterprise module or configuration.
          ProcureX enforces strict role-based governance across procurement functions.
        </p>

        <div className="d-flex flex-column flex-sm-row justify-content-center gap-2">
          <button
            id="btn-return-workspace"
            type="button"
            className="btn btn-px btn-px-primary d-inline-flex align-items-center justify-content-center gap-2"
            onClick={handleReturn}
          >
            <ArrowLeft size={16} />
            <span>Return to Workspace</span>
          </button>

          <button
            id="btn-switch-account"
            type="button"
            className="btn btn-px btn-px-ghost d-inline-flex align-items-center justify-content-center gap-2"
            onClick={handleLogout}
          >
            <LogOut size={16} />
            <span>Sign In Differently</span>
          </button>
        </div>
      </div>
    </div>
  );
};
