import React from 'react';
import { Link } from 'react-router-dom';
import { Compass, ArrowLeft } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';

export const NotFoundView: React.FC = () => {
  const { user } = useAuth();
  const isVendor = user?.roles?.includes('VENDOR_USER') && !user?.roles?.includes('ADMINISTRATOR');
  const homePath = user ? (isVendor ? '/rfqs' : '/requisitions') : '/login';
  const homeLabel = user ? 'Return to Workspace' : 'Return to Sign In';

  return (
    <div
      id="not-found-container"
      className="d-flex align-items-center justify-content-center p-4"
      style={{ minHeight: 'calc(100vh - 120px)' }}
    >
      <div
        className="card border-0 text-center p-4 p-sm-5"
        style={{
          maxWidth: '500px',
          width: '100%',
          background: 'rgba(251, 250, 247, 0.95)',
          borderRadius: '16px',
          boxShadow: '0 20px 40px -12px rgba(32, 35, 31, 0.08)',
        }}
      >
        <div
          className="d-inline-flex align-items-center justify-content-center mx-auto mb-3 rounded-circle"
          style={{
            width: '60px',
            height: '60px',
            background: 'var(--px-warning-bg, #F8ECD1)',
            color: 'var(--px-warning, #5C3D06)',
          }}
        >
          <Compass size={30} aria-hidden="true" />
        </div>
        <div className="mb-2">
          <span
            className="badge rounded-pill px-3 py-1"
            style={{
              background: 'var(--px-warning-bg, #F8ECD1)',
              color: 'var(--px-warning, #5C3D06)',
              fontSize: '0.75rem',
            }}
          >
            404 Not Found
          </span>
        </div>
        <h1 className="h4 fw-bold text-dark mb-2">Page Not Found</h1>
        <p className="text-secondary small mb-4">
          The procurement page or record route you requested does not exist or may have moved.
        </p>
        <Link to={homePath} className="btn btn-primary d-inline-flex align-items-center justify-content-center gap-2">
          <ArrowLeft size={16} aria-hidden="true" />
          <span>{homeLabel}</span>
        </Link>
      </div>
    </div>
  );
};
