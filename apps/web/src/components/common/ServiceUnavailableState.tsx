import React from 'react';
import { Link } from 'react-router-dom';
import { CloudOff, RefreshCw, LogIn } from 'lucide-react';

export interface ServiceUnavailableStateProps {
  message?: string;
  retrying?: boolean;
  onRetry: () => void;
}

/**
 * Friendly recovery panel for temporary cold-starts, free-tier wake-ups, or network interruptions.
 * Deliberately omits internal hostnames, stack traces, and environment details.
 */
export const ServiceUnavailableState: React.FC<ServiceUnavailableStateProps> = ({
  message,
  retrying = false,
  onRetry,
}) => {
  return (
    <div
      className="d-flex align-items-center justify-content-center min-vh-100 p-3"
      style={{
        background: 'var(--px-canvas-oat, #F5F0E7)',
      }}
    >
      <div
        className="card border-0 text-center p-4 p-sm-5"
        role="alert"
        aria-live="polite"
        style={{
          maxWidth: '480px',
          width: '100%',
          borderRadius: '16px',
          background: 'rgba(255, 253, 248, 0.96)',
          boxShadow: '0 20px 40px -12px rgba(31, 33, 29, 0.08)',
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
          <CloudOff size={28} aria-hidden="true" />
        </div>

        <h1 className="h4 fw-bold text-dark mb-2">Service Waking Up</h1>
        <p className="text-secondary small mb-3" style={{ lineHeight: 1.55 }}>
          {message ||
            'ProcureX is temporarily unreachable. Free-tier services can take 30 to 60 seconds to wake after idle periods.'}
        </p>
        <p className="text-muted small mb-4">
          Retry in a few moments or return to the sign-in screen.
        </p>

        <div className="d-flex flex-wrap justify-content-center gap-2">
          <button
            type="button"
            className="btn btn-primary d-inline-flex align-items-center gap-2"
            onClick={onRetry}
            disabled={retrying}
            aria-busy={retrying}
          >
            <RefreshCw size={16} aria-hidden="true" />
            <span>{retrying ? 'Reconnecting...' : 'Retry Connection'}</span>
          </button>
          <Link to="/login" className="btn btn-secondary d-inline-flex align-items-center gap-2">
            <LogIn size={16} aria-hidden="true" />
            <span>Return to Sign In</span>
          </Link>
        </div>
      </div>
    </div>
  );
};
