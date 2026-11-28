import React from 'react';
import { Link } from 'react-router-dom';

interface ControlStripProps {
  title: string;
  subtitle?: string;
  badge?: React.ReactNode;
  actions?: React.ReactNode;
  breadcrumbs?: Array<{ label: string; href?: string } | string>;
}

export const ControlStrip: React.FC<ControlStripProps> = ({
  title,
  subtitle,
  badge,
  actions,
  breadcrumbs,
}) => {
  return (
    <div
      className="border-bottom px-4 py-3 mb-4"
      style={{
        background: 'var(--px-surface-elevated, rgba(251, 250, 247, 0.85))',
        backdropFilter: 'blur(16px)',
        borderBottom: '1px solid var(--px-border, rgba(51, 55, 49, 0.12))',
      }}
    >
      {breadcrumbs && breadcrumbs.length > 0 && (
        <nav aria-label="breadcrumb" className="mb-2">
          <ol className="breadcrumb mb-0" style={{ fontSize: '0.8125rem' }}>
            {breadcrumbs.map((rawBc, idx) => {
              const bc = typeof rawBc === 'string' ? { label: rawBc } : rawBc;
              const isLast = idx === breadcrumbs.length - 1;
              return (
                <li
                  key={idx}
                  className={`breadcrumb-item ${isLast ? 'active text-muted' : ''}`}
                  aria-current={isLast ? 'page' : undefined}
                >
                  {isLast || !bc.href ? (
                    bc.label
                  ) : (
                    <Link to={bc.href} className="text-decoration-none text-secondary">
                      {bc.label}
                    </Link>
                  )}
                </li>
              );
            })}
          </ol>
        </nav>
      )}

      <div className="d-flex align-items-center justify-content-between flex-wrap gap-2">
        <div className="d-flex align-items-center gap-3">
          <h1 className="h4 fw-bold mb-0 text-dark">{title}</h1>
          {badge}
          {subtitle && <span className="text-muted small border-start ps-3">{subtitle}</span>}
        </div>
        {actions && <div className="d-flex align-items-center gap-2">{actions}</div>}
      </div>
    </div>
  );
};
