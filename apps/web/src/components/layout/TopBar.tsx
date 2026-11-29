import React from 'react';
import { Link } from 'react-router-dom';
import { Building, Shield, KeyRound, ChevronDown, Menu } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { getPrimaryRoleLabel } from '../../utils/roles';
import { NotificationDropdown } from './NotificationDropdown';

export interface TopBarProps {
  onToggleMobileNav?: () => void;
  isMobileNavOpen?: boolean;
}

export const TopBar: React.FC<TopBarProps> = ({ onToggleMobileNav, isMobileNavOpen = false }) => {
  const { user, organizations, currentOrg, selectOrganization } = useAuth();
  const primaryRole = getPrimaryRoleLabel(user?.roles);

  return (
    <header className="px-2 px-md-4 py-2 border-bottom d-flex align-items-center justify-content-between gap-2 glass-topbar" style={{ height: '56px', background: 'var(--px-surface-elevated, rgba(255,255,255,0.85))', backdropFilter: 'blur(12px)' }}>
      <div className="d-flex align-items-center gap-2 min-w-0 flex-shrink-1">
        {/* Mobile Navigation Drawer Toggle */}
        <button
          type="button"
          className="btn btn-sm border d-md-none d-flex align-items-center justify-content-center p-2 text-dark flex-shrink-0"
          onClick={onToggleMobileNav}
          aria-label="Toggle navigation menu"
          aria-expanded={isMobileNavOpen}
          style={{ background: 'var(--px-surface-content, #FBFAF7)', borderColor: 'var(--px-border, rgba(51,55,49,0.14))' }}
        >
          <Menu size={18} />
        </button>

        {/* Tenant Switcher Dropdown */}
        <div className="dropdown min-w-0">
          <button
            className="btn btn-sm border d-flex align-items-center gap-2 px-2 px-md-3 fw-medium mw-100"
            type="button"
            data-bs-toggle="dropdown"
            aria-expanded="false"
            style={{ background: 'var(--px-surface-content, #FBFAF7)', borderColor: 'var(--px-border, rgba(51,55,49,0.14))' }}
          >
            <Building size={16} className="text-secondary flex-shrink-0" />
            <span className="text-dark fw-semibold text-truncate" style={{ fontSize: '0.85rem', maxWidth: 'clamp(76px, 24vw, 180px)' }}>{currentOrg?.name || 'Select Organization'}</span>
            <span className="badge bg-secondary-subtle text-secondary ms-1 d-none d-sm-inline">{currentOrg?.code || 'ORG'}</span>
            <ChevronDown size={14} className="text-muted ms-1 flex-shrink-0" />
          </button>
          <ul className="dropdown-menu shadow-sm">
            <li className="dropdown-header text-uppercase small">Available Organizations</li>
            {organizations.map((org, idx) => (
              <li key={org.id || org.code || idx}>
                <button
                  className={`dropdown-item d-flex align-items-center justify-content-between ${
                    currentOrg?.id === org.id ? 'active' : ''
                  }`}
                  onClick={() => selectOrganization(org)}
                >
                  <span>{org.name}</span>
                  <span className="badge bg-light text-dark ms-2">{org.code}</span>
                </button>
              </li>
            ))}
          </ul>
        </div>
      </div>

      <div className="d-flex align-items-center gap-2 gap-md-3 flex-shrink-0">
        {/* Real-Time Procurement Notification Center */}
        <NotificationDropdown />

        {/* Single Concise Primary Role Badge */}
        {user && (
          <span
            className="badge px-2 px-md-3 py-1 d-inline-flex align-items-center gap-1 fw-medium text-truncate"
            style={{
              background: 'var(--px-pine-soft-bg, #E2EEE9)',
              color: 'var(--px-pine-primary, #195C4A)',
              border: '1px solid rgba(25, 92, 74, 0.2)',
              fontSize: '0.78rem',
              borderRadius: '6px',
              maxWidth: 'clamp(112px, 34vw, 220px)',
            }}
            title={primaryRole}
          >
            <Shield size={13} className="flex-shrink-0" />
            <span className="text-truncate">{primaryRole}</span>
          </span>
        )}

        {/* Currency Pill */}
        <div
          className="badge px-2 py-1 text-secondary d-none d-md-inline-flex"
          style={{ background: 'var(--px-surface-content, #FBFAF7)', border: '1px solid var(--px-border, rgba(51,55,49,0.14))', fontSize: '0.75rem' }}
        >
          Base: {currentOrg?.baseCurrency || 'USD'}
        </div>

        {/* Account Security & Sessions Link */}
        {user && (
          <Link
            to="/security"
            className="btn btn-sm border d-inline-flex align-items-center gap-1 px-2 text-dark flex-shrink-0"
            aria-label="Account security and sessions"
            title="Account security and sessions"
            style={{ background: 'var(--px-surface-content, #FBFAF7)', borderColor: 'var(--px-border, rgba(51,55,49,0.14))', fontSize: '0.78rem' }}
          >
            <KeyRound size={14} className="text-secondary" />
            <span className="d-none d-lg-inline">Security</span>
          </Link>
        )}
      </div>
    </header>
  );
};
