import React from 'react';
import { NavLink } from 'react-router-dom';
import {
  FileText,
  CheckSquare,
  Building2,
  FolderTree,
  Users,
  ShieldCheck,
  LogOut,
  Layers,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { getPrimaryRoleLabel } from '../../utils/roles';

export const NavRail: React.FC = () => {
  const { user, logout, hasRole } = useAuth();
  const isVendor = user?.roles?.includes('VENDOR_USER');

  return (
    <aside className="nav-rail" aria-label="Main Navigation">
      <div className="nav-brand">
        <Layers className="text-primary" size={24} />
        <span>ProcureX</span>
      </div>

      <nav className="nav-menu">
        <div className="text-uppercase text-muted px-3 py-2 small fw-bold" style={{ fontSize: '0.7rem' }}>
          Core Procurement
        </div>
        <ul className="list-unstyled mb-3">
          {!isVendor && (
            <li className="nav-item">
              <NavLink to="/requisitions" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                <FileText size={18} />
                <span>Requisitions</span>
              </NavLink>
            </li>
          )}

          {(hasRole('APPROVER') || hasRole('ADMINISTRATOR')) && (
            <>
              <li className="nav-item">
                <NavLink to="/approvals" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                  <CheckSquare size={18} />
                  <span>Approvals</span>
                </NavLink>
              </li>
              <li className="nav-item">
                <NavLink to="/approvals/rules" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                  <Layers size={18} />
                  <span>Approval Matrix</span>
                </NavLink>
              </li>
            </>
          )}

          {(hasRole('PROCUREMENT_MANAGER') || hasRole('ADMINISTRATOR') || isVendor) && (
            <li className="nav-item">
              <NavLink to="/vendors" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                <Building2 size={18} />
                <span>{isVendor ? 'Vendor Profile' : 'Vendors'}</span>
              </NavLink>
            </li>
          )}

          {(hasRole('PROCUREMENT_MANAGER') || hasRole('ADMINISTRATOR') || hasRole('REQUESTER')) && !isVendor && (
            <li className="nav-item">
              <NavLink to="/catalog" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                <FolderTree size={18} />
                <span>Catalog Master</span>
              </NavLink>
            </li>
          )}
        </ul>

        {hasRole('ADMINISTRATOR') && (
          <>
            <div className="text-uppercase text-muted px-3 py-2 small fw-bold" style={{ fontSize: '0.7rem' }}>
              Governance & Admin
            </div>
            <ul className="list-unstyled">
              <li className="nav-item">
                <NavLink to="/organization" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                  <Users size={18} />
                  <span>Org & Users</span>
                </NavLink>
              </li>
              <li className="nav-item">
                <NavLink to="/audit" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                  <ShieldCheck size={18} />
                  <span>Audit Trail</span>
                </NavLink>
              </li>
            </ul>
          </>
        )}
      </nav>

      <div className="nav-footer d-flex align-items-center justify-content-between">
        <div className="text-truncate me-2" style={{ maxWidth: '140px' }}>
          <div className="fw-semibold text-white small text-truncate">
            {user ? `${user.firstName} ${user.lastName}` : 'User'}
          </div>
          <div className="text-muted" style={{ fontSize: '0.75rem' }}>
            {getPrimaryRoleLabel(user?.roles)}
          </div>
        </div>
        <button
          onClick={logout}
          className="btn btn-sm btn-outline-secondary text-white border-0 p-1"
          title="Sign out"
          aria-label="Sign out"
        >
          <LogOut size={16} />
        </button>
      </div>
    </aside>
  );
};
