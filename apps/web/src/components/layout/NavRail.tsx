import React, { useEffect, useState } from 'react';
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
  Compass,
  ShoppingCart,
  TrendingUp,
  Database,
  ChevronDown,
  ChevronRight,
  X,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { getPrimaryRoleLabel } from '../../utils/roles';

export interface NavRailProps {
  mobileOpen?: boolean;
  onClose?: () => void;
}

type GroupKey = 'procurement' | 'suppliers' | 'insights' | 'admin';

export const NavRail: React.FC<NavRailProps> = ({ mobileOpen = false, onClose }) => {
  const { user, logout, hasRole } = useAuth();
  const isVendor = user?.roles?.includes('VENDOR_USER');
  const isAdmin = user?.roles?.includes('ADMINISTRATOR');

  const [openGroups, setOpenGroups] = useState<Record<GroupKey, boolean>>({
    procurement: true,
    suppliers: true,
    insights: true,
    admin: true,
  });

  const toggleGroup = (key: GroupKey) => {
    setOpenGroups((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  // Handle Escape key to close mobile drawer
  useEffect(() => {
    if (!mobileOpen || !onClose) return;
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [mobileOpen, onClose]);

  const handleLinkClick = () => {
    if (mobileOpen && onClose) {
      onClose();
    }
  };

  const renderGroupHeader = (key: GroupKey, label: string) => {
    const expanded = openGroups[key];
    return (
      <button
        type="button"
        onClick={() => toggleGroup(key)}
        aria-expanded={expanded}
        aria-controls={`nav-group-${key}`}
        className="btn btn-link text-uppercase text-muted px-3 py-2 w-100 d-flex align-items-center justify-content-between text-decoration-none fw-bold"
        style={{ fontSize: '0.7rem', letterSpacing: '0.05em' }}
      >
        <span>{label}</span>
        {expanded ? <ChevronDown size={13} aria-hidden="true" /> : <ChevronRight size={13} aria-hidden="true" />}
      </button>
    );
  };

  return (
    <>
      {mobileOpen && (
        <div
          className="nav-backdrop d-md-none"
          onClick={onClose}
          aria-hidden="true"
        />
      )}
      <aside
        className={`nav-rail ${mobileOpen ? 'mobile-open' : ''}`}
        aria-label="Main Navigation"
        role={mobileOpen ? 'dialog' : undefined}
        aria-modal={mobileOpen ? true : undefined}
      >
        <div className="nav-brand justify-content-between">
          <div className="d-flex align-items-center gap-2">
            <Layers className="text-primary" size={24} />
            <span>ProcureX</span>
          </div>
          {mobileOpen && (
            <button
              type="button"
              className="btn btn-sm btn-link text-white d-md-none p-1"
              onClick={onClose}
              aria-label="Close navigation"
            >
              <X size={20} />
            </button>
          )}
        </div>

        <nav className="nav-menu">
          {/* Procurement Group */}
          {renderGroupHeader('procurement', 'Procurement')}
          {openGroups.procurement && (
            <ul id="nav-group-procurement" className="list-unstyled mb-2">
              {!isVendor && (
                <li className="nav-item">
                  <NavLink to="/requisitions" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <FileText size={18} />
                    <span>Requisitions</span>
                  </NavLink>
                </li>
              )}

              <li className="nav-item">
                <NavLink to="/rfqs" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                  <Compass size={18} />
                  <span>Sourcing & RFQ</span>
                </NavLink>
              </li>

              <li className="nav-item">
                <NavLink to="/orders" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                  <ShoppingCart size={18} />
                  <span>Purchase Orders</span>
                </NavLink>
              </li>

              {(hasRole('APPROVER') || hasRole('ADMINISTRATOR')) && (
                <li className="nav-item">
                  <NavLink to="/approvals" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <CheckSquare size={18} />
                    <span>Approval Inbox</span>
                  </NavLink>
                </li>
              )}
            </ul>
          )}

          {/* Suppliers & Masters Group */}
          {renderGroupHeader('suppliers', 'Suppliers & Masters')}
          {openGroups.suppliers && (
            <ul id="nav-group-suppliers" className="list-unstyled mb-2">
              {isVendor ? (
                <>
                  <li className="nav-item">
                    <NavLink to="/vendors/me" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                      <Building2 size={18} />
                      <span>Vendor Profile</span>
                    </NavLink>
                  </li>
                  <li className="nav-item">
                    <NavLink to="/vendors/my-scorecard" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                      <TrendingUp size={18} />
                      <span>Performance Scorecard</span>
                    </NavLink>
                  </li>
                </>
              ) : (hasRole('ADMINISTRATOR') || hasRole('APPROVER') || hasRole('REQUESTER')) && (
                <li className="nav-item">
                  <NavLink to="/vendors" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <Building2 size={18} />
                    <span>Vendors</span>
                  </NavLink>
                </li>
              )}

              {(hasRole('ADMINISTRATOR') || hasRole('REQUESTER')) && !isVendor && (
                <li className="nav-item">
                  <NavLink to="/catalog" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <FolderTree size={18} />
                    <span>Catalog Master</span>
                  </NavLink>
                </li>
              )}
            </ul>
          )}

          {/* Insights & Compliance Group */}
          {renderGroupHeader('insights', 'Insights & Compliance')}
          {openGroups.insights && (
            <ul id="nav-group-insights" className="list-unstyled mb-2">
              <li className="nav-item">
                <NavLink to="/reports" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                  <TrendingUp size={18} />
                  <span>Analytics & Reports</span>
                </NavLink>
              </li>

              {hasRole('ADMINISTRATOR') && (
                <li className="nav-item">
                  <NavLink to="/audit" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <ShieldCheck size={18} />
                    <span>Audit Trail</span>
                  </NavLink>
                </li>
              )}
            </ul>
          )}

          {/* Administration Group */}
          {isAdmin && (
            <>
              {renderGroupHeader('admin', 'Administration')}
              {openGroups.admin && (
                <ul id="nav-group-admin" className="list-unstyled">
                  <li className="nav-item">
                    <NavLink to="/approvals/rules" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                      <Layers size={18} />
                      <span>Approval Rules</span>
                    </NavLink>
                  </li>
                  <li className="nav-item">
                    <NavLink to="/organization" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                      <Users size={18} />
                      <span>Organization & Users</span>
                    </NavLink>
                  </li>
                  <li className="nav-item">
                    <NavLink to="/admin/data" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                      <Database size={18} />
                      <span>Data Explorer</span>
                    </NavLink>
                  </li>
                </ul>
              )}
            </>
          )}
        </nav>

        <div className="nav-footer d-flex align-items-center justify-content-between">
          <div className="text-truncate me-2" style={{ maxWidth: '140px' }}>
            <div className="fw-semibold text-white small text-truncate">
              {user ? `${user.firstName} ${user.lastName}` : 'User'}
            </div>
            <div className="text-muted" style={{ fontSize: '0.72rem' }}>
              {getPrimaryRoleLabel(user?.roles)}
            </div>
          </div>
          <button
            type="button"
            onClick={logout}
            className="btn btn-link text-muted p-1"
            title="Sign out"
            aria-label="Sign out"
          >
            <LogOut size={18} />
          </button>
        </div>
      </aside>
    </>
  );
};
