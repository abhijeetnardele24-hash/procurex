import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useOptionalAuth } from '../../context/AuthContext';
import { vendorApi } from '../../api/vendorApi';
import { Vendor } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ModalDialog } from '../../components/common/ModalDialog';
import { ControlStrip } from '../../components/layout/ControlStrip';
import {
  UserPlus,
  Building2,
  AlertCircle,
  ShieldCheck,
  ShieldAlert,
} from 'lucide-react';

export const VendorDirectoryView: React.FC = () => {
  const navigate = useNavigate();
  const auth = useOptionalAuth();
  const isAdmin = auth
    ? typeof auth.hasRole === 'function'
      ? auth.hasRole('ADMINISTRATOR')
      : Boolean(auth.user?.roles?.includes('ADMINISTRATOR'))
    : true;
  const [vendors, setVendors] = useState<Vendor[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');

  const [showInviteModal, setShowInviteModal] = useState(false);
  const [inviting, setInviting] = useState(false);
  const [inviteLegalName, setInviteLegalName] = useState('');
  const [inviteEmail, setInviteEmail] = useState('');
  const [inviteResult, setInviteResult] = useState<{ email: string; link?: string } | null>(null);

  const loadVendors = async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await vendorApi.listVendors();
      setVendors(data);
    } catch (err: any) {
      setError(err.message || 'Failed to load vendors');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadVendors();
  }, []);

  const handleInvite = async (e: React.FormEvent) => {
    e.preventDefault();
    setInviting(true);
    setError(null);

    try {
      const res = await vendorApi.inviteVendor(inviteLegalName, inviteEmail);
      const regUrl = res.token
        ? `${window.location.origin}/vendor-register?token=${encodeURIComponent(res.token)}`
        : undefined;
      setInviteResult({
        email: inviteEmail,
        link: regUrl,
      });
      loadVendors();
    } catch (err: any) {
      setError(err.message || 'Failed to send vendor invitation');
    } finally {
      setInviting(false);
    }
  };

  const filteredVendors = vendors.filter((v) => {
    const matchesSearch =
      v.legalName.toLowerCase().includes(search.toLowerCase()) ||
      v.vendorCode.toLowerCase().includes(search.toLowerCase()) ||
      v.taxId?.toLowerCase().includes(search.toLowerCase());
    const matchesStatus = statusFilter === 'ALL' || v.status === statusFilter;
    return matchesSearch && matchesStatus;
  });

  return (
    <div className="view-container">
      <ControlStrip
        breadcrumbs={['ProcureX', 'Vendors', 'Directory']}
        title="Vendor Directory & Onboarding"
        actions={
          isAdmin ? (
            <button
              className="btn-px btn-px-primary"
              onClick={() => {
                setInviteResult(null);
                setInviteLegalName('');
                setInviteEmail('');
                setShowInviteModal(true);
              }}
              id="btn-invite-vendor"
            >
              <UserPlus size={16} /> Invite new vendor
            </button>
          ) : undefined
        }
      />

      {error && (
        <div className="alert-px alert-px-danger mb-4 d-flex flex-wrap align-items-center justify-content-between gap-2" role="alert">
          <div className="d-flex align-items-center">
            <AlertCircle size={18} className="me-2 text-danger flex-shrink-0" aria-hidden="true" />
            <span>{error}</span>
          </div>
          <button type="button" className="btn-px btn-px-sm btn-px-secondary" onClick={loadVendors} disabled={loading}>
            Retry
          </button>
        </div>
      )}

      {/* Filter and Search Bar */}
      <div className="surface-card p-3 mb-4">
        <div className="row g-3">
          <div className="col-md-9 col-sm-12">
            <div className="input-group-px">
              <input
                type="text"
                aria-label="Search vendors by legal name, code, or tax ID"
                placeholder="Search by vendor legal name, code, or tax ID..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                className="form-control-px"
              />
            </div>
          </div>
          <div className="col-md-3 col-sm-12">
            <select
              aria-label="Filter vendors by status"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="form-control-px"
            >
              <option value="ALL">All statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="INVITED">Invited</option>
              <option value="SUBMITTED">Submitted</option>
              <option value="SUSPENDED">Suspended</option>
            </select>
          </div>
        </div>
      </div>

      {loading ? (
        <div className="surface-card p-5 text-center text-muted">
          Loading commercial vendor records...
        </div>
      ) : filteredVendors.length === 0 ? (
        <div className="surface-card p-5 text-center">
          <Building2 size={32} className="text-muted mb-2" />
          <h4 className="fw-semibold text-dark">No vendors found</h4>
          <p className="text-muted small mb-3">
            {search || statusFilter !== 'ALL'
              ? 'No suppliers match the current search or status filter.'
              : 'Begin by inviting commercial suppliers to self-onboard and submit credentials.'}
          </p>
          {isAdmin && (
            <button
              className="btn-px btn-px-primary"
              onClick={() => setShowInviteModal(true)}
            >
              <UserPlus size={16} /> Invite supplier
            </button>
          )}
        </div>
      ) : (
        <div className="table-enterprise-container">
          <div className="table-scroll">
            <table className="table-enterprise">
              <thead>
                <tr>
                  <th style={{ width: '130px' }}>Vendor code</th>
                  <th>Legal name</th>
                  <th style={{ width: '140px' }}>Tax identifier</th>
                  <th style={{ width: '150px' }}>Terms & currency</th>
                  <th style={{ width: '130px' }}>Compliance</th>
                  <th style={{ width: '120px' }}>Status</th>
                  <th style={{ width: '110px', textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {filteredVendors.map((vendor) => (
                  <tr
                    key={vendor.id}
                    style={{ cursor: 'pointer' }}
                    onClick={() => navigate(`/vendors/${vendor.id}`)}
                  >
                    <td>
                      <span className="font-monospace fw-semibold px-2 py-0.5 rounded bg-surface-subtle border">
                        {vendor.vendorCode}
                      </span>
                    </td>
                    <td>
                      <div className="fw-semibold text-dark">{vendor.legalName}</div>
                      {vendor.contactEmail && (
                        <div className="small text-muted">{vendor.contactEmail}</div>
                      )}
                    </td>
                    <td>
                      <span className="font-monospace small text-muted">
                        {vendor.taxId || '—'}
                      </span>
                    </td>
                    <td className="small text-muted">
                      {vendor.paymentTerms} • {vendor.currency}
                    </td>
                    <td>
                      {vendor.hasActiveCompliance ? (
                        <span className="badge-px badge-px-success d-inline-flex align-items-center gap-1">
                          <ShieldCheck size={12} /> Verified
                        </span>
                      ) : (
                        <span className="badge-px badge-px-warning d-inline-flex align-items-center gap-1">
                          <ShieldAlert size={12} /> Pending / expired
                        </span>
                      )}
                    </td>
                    <td>
                      <StatusBadge status={vendor.status} />
                    </td>
                    <td style={{ textAlign: 'right' }}>
                      <button
                        className="btn-px btn-px-sm btn-px-secondary"
                        onClick={(e) => {
                          e.stopPropagation();
                          navigate(`/vendors/${vendor.id}`);
                        }}
                      >
                        Details
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Modal: Invite Vendor */}
      <ModalDialog
        isOpen={showInviteModal}
        title="Invite commercial vendor"
        subtitle="Issue a secure, time-limited self-service onboarding token."
        onClose={() => {
          setShowInviteModal(false);
          setInviteResult(null);
        }}
        closeDisabled={inviting}
        maxWidth="520px"
      >
        {inviteResult ? (
          <div>
            <div className="alert-px alert-px-success mb-3">
              <strong>Invitation email queued.</strong>
              <p className="small mb-2 mt-1">
                A secure registration link is being sent to {inviteResult.email}.
              </p>
              {inviteResult.link && (
                <>
                  <p className="small mb-2">Demo token exposure is enabled. You may also copy this registration link:</p>
                  <input
                    type="text"
                    readOnly
                    aria-label="Generated vendor registration link"
                    value={inviteResult.link}
                    className="form-control-px font-monospace small"
                    onClick={(e) => (e.target as HTMLInputElement).select()}
                  />
                </>
              )}
            </div>
            <div className="d-flex justify-content-end">
              <button
                type="button"
                className="btn-px btn-px-primary"
                onClick={() => {
                  setShowInviteModal(false);
                  setInviteResult(null);
                }}
              >
                Done
              </button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleInvite}>
            <div className="mb-3">
              <label className="form-label-px" htmlFor="invite-vendor-legal-name">
                Entity legal registered name *
              </label>
              <input
                id="invite-vendor-legal-name"
                type="text"
                required
                placeholder="e.g., Global Industrial Supplies Inc."
                value={inviteLegalName}
                onChange={(e) => setInviteLegalName(e.target.value)}
                className="form-control-px"
              />
            </div>

            <div className="mb-4">
              <label className="form-label-px" htmlFor="invite-vendor-email">
                Primary commercial contact email *
              </label>
              <input
                id="invite-vendor-email"
                type="email"
                required
                placeholder="procurement@supplier.com"
                value={inviteEmail}
                onChange={(e) => setInviteEmail(e.target.value)}
                className="form-control-px"
              />
            </div>

            <div className="d-flex justify-content-end gap-2">
              <button
                type="button"
                className="btn-px btn-px-ghost"
                onClick={() => setShowInviteModal(false)}
                disabled={inviting}
              >
                Cancel
              </button>
              <button
                type="submit"
                className="btn-px btn-px-primary"
                disabled={inviting}
                id="btn-submit-invite"
              >
                {inviting ? 'Generating invitation...' : 'Send invitation'}
              </button>
            </div>
          </form>
        )}
      </ModalDialog>
    </div>
  );
};
