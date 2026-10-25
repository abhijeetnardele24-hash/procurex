import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { vendorApi } from '../../api/vendorApi';
import { Vendor } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';

export const VendorDirectoryView: React.FC = () => {
  const navigate = useNavigate();
  const [vendors, setVendors] = useState<Vendor[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');

  const [showInviteModal, setShowInviteModal] = useState(false);
  const [inviting, setInviting] = useState(false);
  const [inviteLegalName, setInviteLegalName] = useState('');
  const [inviteEmail, setInviteEmail] = useState('');
  const [inviteResult, setInviteResult] = useState<{ token: string; link: string } | null>(null);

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
      const regUrl = `${window.location.origin}/vendor-register?token=${res.token}`;
      setInviteResult({
        token: res.token,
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
      <div className="view-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.5rem' }}>
        <div>
          <h1 style={{ margin: 0, fontSize: '1.5rem', fontWeight: 600 }}>Vendor Directory & Onboarding</h1>
          <p style={{ margin: '0.25rem 0 0', color: 'var(--color-text-secondary)', fontSize: '0.875rem' }}>
            Maintain commercial counterparties, tax validation, and regulatory compliance lifecycle (FR-VEN-001..012).
          </p>
        </div>
        <button
          className="btn btn-primary"
          onClick={() => {
            setInviteResult(null);
            setInviteLegalName('');
            setInviteEmail('');
            setShowInviteModal(true);
          }}
          id="btn-invite-vendor"
        >
          + Invite New Vendor
        </button>
      </div>

      {error && (
        <div className="alert alert-danger" style={{ marginBottom: '1rem', padding: '0.75rem 1rem', background: '#fee2e2', color: '#991b1b', borderRadius: '4px' }}>
          {error}
        </div>
      )}

      {/* Filter and Search Bar */}
      <div className="card" style={{ marginBottom: '1rem', padding: '1rem', background: 'var(--color-surface)', display: 'flex', gap: '1rem', flexWrap: 'wrap' }}>
        <input
          type="text"
          placeholder="Search by vendor name, code, or Tax ID..."
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          style={{ flex: 1, minWidth: '240px', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
        />
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          style={{ padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
        >
          <option value="ALL">All Statuses</option>
          <option value="ACTIVE">Active</option>
          <option value="INVITED">Invited</option>
          <option value="SUBMITTED">Submitted</option>
          <option value="SUSPENDED">Suspended</option>
        </select>
      </div>

      {loading ? (
        <div style={{ textAlign: 'center', padding: '3rem', color: 'var(--color-text-secondary)' }}>
          Loading vendor records...
        </div>
      ) : filteredVendors.length === 0 ? (
        <div className="card" style={{ padding: '3rem', textAlign: 'center', background: 'var(--color-surface)' }}>
          <h3>No Vendors Found</h3>
          <p style={{ color: 'var(--color-text-secondary)', margin: '0.5rem auto 1.5rem', maxWidth: '420px' }}>
            {search || statusFilter !== 'ALL'
              ? 'No vendors match your search criteria.'
              : 'Begin by inviting commercial suppliers to self-onboard and submit compliance credentials.'}
          </p>
          <button className="btn btn-primary" onClick={() => setShowInviteModal(true)}>
            Invite Supplier
          </button>
        </div>
      ) : (
        <div className="card" style={{ overflowX: 'auto', background: 'var(--color-surface)', borderRadius: '6px', border: '1px solid var(--color-border)' }}>
          <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Vendor Code</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Legal Name</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Tax Identifier</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Terms & Currency</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Compliance</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Status</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)', textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredVendors.map((vendor) => (
                <tr
                  key={vendor.id}
                  style={{ borderBottom: '1px solid var(--color-border)', cursor: 'pointer' }}
                  onClick={() => navigate(`/vendors/${vendor.id}`)}
                >
                  <td style={{ padding: '0.75rem 1rem', fontFamily: 'monospace', fontWeight: 600 }}>
                    {vendor.vendorCode}
                  </td>
                  <td style={{ padding: '0.75rem 1rem' }}>
                    <div style={{ fontWeight: 600 }}>{vendor.legalName}</div>
                    {vendor.contactEmail && (
                      <div style={{ fontSize: '0.75rem', color: 'var(--color-text-secondary)' }}>
                        {vendor.contactEmail}
                      </div>
                    )}
                  </td>
                  <td style={{ padding: '0.75rem 1rem', fontFamily: 'monospace' }}>
                    {vendor.taxId || '—'}
                  </td>
                  <td style={{ padding: '0.75rem 1rem', fontSize: '0.85rem' }}>
                    {vendor.paymentTerms} • {vendor.currency}
                  </td>
                  <td style={{ padding: '0.75rem 1rem' }}>
                    {vendor.hasActiveCompliance ? (
                      <span className="badge badge-success" style={{ background: '#dcfce7', color: '#166534', padding: '0.2rem 0.5rem', borderRadius: '4px', fontSize: '0.75rem' }}>
                        Verified
                      </span>
                    ) : (
                      <span className="badge badge-warning" style={{ background: '#fef3c7', color: '#92400e', padding: '0.2rem 0.5rem', borderRadius: '4px', fontSize: '0.75rem' }}>
                        Pending/Expired
                      </span>
                    )}
                  </td>
                  <td style={{ padding: '0.75rem 1rem' }}>
                    <StatusBadge status={vendor.status} />
                  </td>
                  <td style={{ padding: '0.75rem 1rem', textAlign: 'right' }}>
                    <button
                      className="btn btn-sm btn-outline"
                      onClick={(e) => {
                        e.stopPropagation();
                        navigate(`/vendors/${vendor.id}`);
                      }}
                      style={{ fontSize: '0.75rem', padding: '0.25rem 0.5rem' }}
                    >
                      View Details
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Modal: Invite Vendor */}
      {showInviteModal && (
        <div
          className="modal-backdrop"
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(0,0,0,0.5)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 1000,
          }}
        >
          <div
            className="modal-card"
            style={{
              background: 'var(--color-surface)',
              borderRadius: '8px',
              padding: '1.5rem',
              width: '100%',
              maxWidth: '520px',
              boxShadow: '0 20px 25px -5px rgba(0,0,0,0.1)',
            }}
          >
            <h2 style={{ margin: '0 0 0.5rem', fontSize: '1.25rem' }}>Invite Commercial Vendor</h2>
            <p style={{ margin: '0 0 1.25rem', color: 'var(--color-text-secondary)', fontSize: '0.85rem' }}>
              Issue a secure, time-limited self-service onboarding token (FR-VEN-001, FR-VEN-002).
            </p>

            {inviteResult ? (
              <div>
                <div className="alert alert-success" style={{ background: '#dcfce7', color: '#166534', padding: '1rem', borderRadius: '4px', marginBottom: '1rem' }}>
                  <strong>Vendor Invitation Created!</strong>
                  <p style={{ margin: '0.5rem 0 0', fontSize: '0.85rem' }}>
                    Provide this registration link to the vendor representative:
                  </p>
                  <input
                    type="text"
                    readOnly
                    value={inviteResult.link}
                    style={{
                      width: '100%',
                      marginTop: '0.5rem',
                      padding: '0.5rem',
                      fontFamily: 'monospace',
                      fontSize: '0.8rem',
                      border: '1px solid #86efac',
                      borderRadius: '4px',
                      background: '#fff',
                    }}
                    onClick={(e) => (e.target as HTMLInputElement).select()}
                  />
                </div>
                <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                  <button
                    className="btn btn-primary"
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
                <div style={{ marginBottom: '1rem' }}>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Entity Legal Registered Name *
                  </label>
                  <input
                    type="text"
                    required
                    placeholder="e.g., Global Industrial Supplies Inc."
                    value={inviteLegalName}
                    onChange={(e) => setInviteLegalName(e.target.value)}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  />
                </div>

                <div style={{ marginBottom: '1.5rem' }}>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Primary Commercial Contact Email *
                  </label>
                  <input
                    type="email"
                    required
                    placeholder="procurement@supplier.com"
                    value={inviteEmail}
                    onChange={(e) => setInviteEmail(e.target.value)}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  />
                </div>

                <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                  <button
                    type="button"
                    className="btn btn-outline"
                    onClick={() => setShowInviteModal(false)}
                    disabled={inviting}
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={inviting}
                    id="btn-submit-invite"
                  >
                    {inviting ? 'Generating Invitation...' : 'Send Invitation'}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
