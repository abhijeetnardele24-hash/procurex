import React from 'react';
import { Building, Shield, ChevronDown } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';

export const TopBar: React.FC = () => {
  const { user, organizations, currentOrg, selectOrganization } = useAuth();

  return (
    <header className="px-4 py-2 bg-white border-bottom d-flex align-items-center justify-content-between" style={{ height: '56px' }}>
      <div className="d-flex align-items-center gap-3">
        {/* Tenant Switcher Dropdown */}
        <div className="dropdown">
          <button
            className="btn btn-sm btn-light border d-flex align-items-center gap-2 px-3 fw-medium"
            type="button"
            data-bs-toggle="dropdown"
            aria-expanded="false"
          >
            <Building size={16} className="text-secondary" />
            <span className="text-dark">{currentOrg?.name || 'Select Organization'}</span>
            <span className="badge bg-secondary-subtle text-secondary ms-1">{currentOrg?.code || 'ORG'}</span>
            <ChevronDown size={14} className="text-muted ms-1" />
          </button>
          <ul className="dropdown-menu shadow-sm">
            <li className="dropdown-header text-uppercase small">Available Organizations</li>
            {organizations.map((org) => (
              <li key={org.id}>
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

      <div className="d-flex align-items-center gap-3">
        {/* User Role Badges */}
        <div className="d-flex align-items-center gap-1">
          {user?.roles?.map((role) => (
            <span key={role} className="badge bg-primary-subtle text-primary border border-primary-subtle px-2 py-1">
              <Shield size={12} className="me-1" />
              {role}
            </span>
          ))}
        </div>

        {/* Currency Pill */}
        <div className="badge bg-light text-secondary border px-2 py-1">
          Base: {currentOrg?.baseCurrency || 'USD'}
        </div>
      </div>
    </header>
  );
};
