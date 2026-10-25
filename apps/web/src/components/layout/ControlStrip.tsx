import React from 'react';

interface ControlStripProps {
  title: string;
  subtitle?: string;
  badge?: React.ReactNode;
  actions?: React.ReactNode;
  breadcrumbs?: Array<{ label: string; href?: string }>;
}

export const ControlStrip: React.FC<ControlStripProps> = ({
  title,
  subtitle,
  badge,
  actions,
  breadcrumbs,
}) => {
  return (
    <div className="bg-white border-bottom px-4 py-3 mb-4">
      {breadcrumbs && breadcrumbs.length > 0 && (
        <nav aria-label="breadcrumb" className="mb-2">
          <ol className="breadcrumb mb-0" style={{ fontSize: '0.8125rem' }}>
            {breadcrumbs.map((bc, idx) => {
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
                    <a href={bc.href} className="text-decoration-none text-secondary">
                      {bc.label}
                    </a>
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
