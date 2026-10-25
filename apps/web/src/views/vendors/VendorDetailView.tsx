import React, { useEffect, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { vendorApi } from '../../api/vendorApi';
import { Vendor, VendorComplianceDoc } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';

export const VendorDetailView: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();

  const [vendor, setVendor] = useState<Vendor | null>(null);
  const [complianceDocs, setComplianceDocs] = useState<VendorComplianceDoc[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  // Bank Details Reveal Modal
  const [decryptedBank, setDecryptedBank] = useState<{
    bankName: string;
    routingNumber: string;
    accountNumber: string;
    accountHolderName: string;
  } | null>(null);
  const [revealingBank, setRevealingBank] = useState(false);
  const [showBankModal, setShowBankModal] = useState(false);

  // Status Modal (e.g. Suspend with Reason)
  const [showStatusModal, setShowStatusModal] = useState(false);
  const [targetStatus, setTargetStatus] = useState<'ACTIVE' | 'SUSPENDED'>('ACTIVE');
  const [statusReason, setStatusReason] = useState('');
  const [updatingStatus, setUpdatingStatus] = useState(false);

  const loadVendorData = async () => {
    if (!id) return;
    setLoading(true);
    setError(null);
    try {
      const [v, docs] = await Promise.all([
        vendorApi.getVendor(id),
        vendorApi.listComplianceDocs(id),
      ]);
      setVendor(v);
      setComplianceDocs(docs);
    } catch (err: any) {
      setError(err.message || 'Failed to load vendor details');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadVendorData();
  }, [id]);

  const handleRevealBankDetails = async () => {
    if (!id) return;
    setRevealingBank(true);
    setError(null);
    try {
      const details = await vendorApi.getBankDetails(id);
      setDecryptedBank(details);
      setShowBankModal(true);
    } catch (err: any) {
      setError(err.message || 'Failed to decrypt bank details. Audit alert recorded.');
    } finally {
      setRevealingBank(false);
    }
  };

  const handleUpdateStatus = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id) return;
    setUpdatingStatus(true);
    setError(null);
    setSuccess(null);

    try {
      await vendorApi.updateStatus(id, targetStatus, statusReason || undefined);
      setSuccess(`Vendor status successfully updated to ${targetStatus}.`);
      setShowStatusModal(false);
      setStatusReason('');
      loadVendorData();
    } catch (err: any) {
      setError(err.message || 'Failed to update vendor status');
    } finally {
      setUpdatingStatus(false);
    }
  };

  const handleVerifyDoc = async (docId: string, status: 'VERIFIED' | 'REJECTED') => {
    if (!id) return;
    try {
      await vendorApi.verifyComplianceDoc(id, docId, status);
      setSuccess(`Compliance document marked as ${status}.`);
      loadVendorData();
    } catch (err: any) {
      setError(err.message || 'Failed to update document verification status');
    }
  };

  if (loading) {
    return (
      <div className="view-container" style={{ textAlign: 'center', padding: '4rem 1rem', color: 'var(--color-text-secondary)' }}>
        Loading commercial vendor profile...
      </div>
    );
  }

  if (!vendor) {
    return (
      <div className="view-container">
        <div className="card" style={{ padding: '2rem', textAlign: 'center' }}>
          <h2>Vendor Not Found</h2>
          <button className="btn btn-primary" onClick={() => navigate('/vendors')} style={{ marginTop: '1rem' }}>
            Back to Directory
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="view-container">
      {/* Top Navigation & Actions */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.5rem' }}>
        <div>
          <button
            onClick={() => navigate('/vendors')}
            className="btn btn-outline"
            style={{ marginBottom: '0.5rem', fontSize: '0.8rem', padding: '0.2rem 0.5rem' }}
          >
            ← Back to Vendors
          </button>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
            <h1 style={{ margin: 0, fontSize: '1.5rem', fontWeight: 600 }}>{vendor.legalName}</h1>
            <span style={{ fontFamily: 'monospace', color: 'var(--color-text-secondary)', fontSize: '0.9rem' }}>
              ({vendor.vendorCode})
            </span>
            <StatusBadge status={vendor.status} />
          </div>
        </div>

        <div style={{ display: 'flex', gap: '0.75rem' }}>
          {vendor.status === 'ACTIVE' ? (
            <button
              className="btn btn-danger"
              onClick={() => {
                setTargetStatus('SUSPENDED');
                setShowStatusModal(true);
              }}
              id="btn-suspend-vendor"
            >
              Suspend Vendor
            </button>
          ) : (
            <button
              className="btn btn-primary"
              onClick={() => {
                setTargetStatus('ACTIVE');
                setShowStatusModal(true);
              }}
              id="btn-activate-vendor"
            >
              Activate Vendor
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="alert alert-danger" style={{ marginBottom: '1rem', padding: '0.75rem 1rem', background: '#fee2e2', color: '#991b1b', borderRadius: '4px' }}>
          {error}
        </div>
      )}

      {success && (
        <div className="alert alert-success" style={{ marginBottom: '1rem', padding: '0.75rem 1rem', background: '#dcfce7', color: '#166534', borderRadius: '4px' }}>
          {success}
        </div>
      )}

      {/* Suspended Warning Banner */}
      {vendor.status === 'SUSPENDED' && (
        <div className="alert alert-warning" style={{ marginBottom: '1.5rem', padding: '1rem', background: '#fef3c7', color: '#92400e', borderRadius: '6px', border: '1px solid #fde68a' }}>
          <div style={{ fontWeight: 600, fontSize: '0.95rem' }}>⚠️ Vendor is Suspended (FR-VEN-010)</div>
          <p style={{ margin: '0.25rem 0 0', fontSize: '0.85rem' }}>
            All commercial transactions, quotation invitations, and purchase order awards for this vendor are strictly blocked by the system.
          </p>
        </div>
      )}

      {/* Main Grid: Master Data & Bank Details */}
      <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: '1.5rem', marginBottom: '1.5rem' }}>
        {/* Master Commercial Information */}
        <div className="card" style={{ background: 'var(--color-surface)', padding: '1.25rem', borderRadius: '6px', border: '1px solid var(--color-border)' }}>
          <h2 style={{ fontSize: '1.1rem', margin: '0 0 1rem', borderBottom: '1px solid var(--color-border)', paddingBottom: '0.5rem' }}>
            Commercial Entity Master
          </h2>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', fontSize: '0.9rem' }}>
            <div>
              <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', textTransform: 'uppercase' }}>Trade Name (DBA)</div>
              <div style={{ fontWeight: 500, marginTop: '0.25rem' }}>{vendor.tradeName || '—'}</div>
            </div>
            <div>
              <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', textTransform: 'uppercase' }}>Tax Identifier / EIN / VAT</div>
              <div style={{ fontWeight: 600, fontFamily: 'monospace', marginTop: '0.25rem' }}>{vendor.taxId || '—'}</div>
            </div>
            <div>
              <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', textTransform: 'uppercase' }}>Business Structure</div>
              <div style={{ fontWeight: 500, marginTop: '0.25rem' }}>{vendor.businessStructure || 'Corporation'}</div>
            </div>
            <div>
              <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', textTransform: 'uppercase' }}>Operating Currency</div>
              <div style={{ fontWeight: 600, marginTop: '0.25rem' }}>{vendor.currency}</div>
            </div>
            <div>
              <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', textTransform: 'uppercase' }}>Commercial Payment Terms</div>
              <div style={{ fontWeight: 500, marginTop: '0.25rem' }}>{vendor.paymentTerms}</div>
            </div>
            <div>
              <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', textTransform: 'uppercase' }}>Primary Contact Email</div>
              <div style={{ fontWeight: 500, marginTop: '0.25rem' }}>{vendor.contactEmail}</div>
            </div>
            <div>
              <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', textTransform: 'uppercase' }}>Contact Phone</div>
              <div style={{ fontWeight: 500, marginTop: '0.25rem' }}>{vendor.contactPhone || '—'}</div>
            </div>
            <div>
              <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', textTransform: 'uppercase' }}>Onboarding Date</div>
              <div style={{ fontWeight: 500, marginTop: '0.25rem' }}>
                {new Date(vendor.createdAt).toLocaleDateString()}
              </div>
            </div>
          </div>
        </div>

        {/* Encrypted Bank Details Card */}
        <div className="card" style={{ background: 'var(--color-surface)', padding: '1.25rem', borderRadius: '6px', border: '1px solid var(--color-border)', display: 'flex', flexDirection: 'column', justifyContent: 'space-between' }}>
          <div>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.75rem', borderBottom: '1px solid var(--color-border)', paddingBottom: '0.5rem' }}>
              <h2 style={{ fontSize: '1.1rem', margin: 0 }}>Banking & Settlement</h2>
              <span className="badge badge-secondary" style={{ fontSize: '0.7rem', padding: '0.2rem 0.4rem', background: 'var(--color-bg-secondary)' }}>
                AES-256-GCM
              </span>
            </div>
            {vendor.bankDetails ? (
              <div style={{ fontSize: '0.85rem' }}>
                <div style={{ marginBottom: '0.75rem' }}>
                  <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem' }}>Bank Name</div>
                  <div style={{ fontWeight: 600 }}>{vendor.bankDetails.bankName}</div>
                </div>
                <div style={{ marginBottom: '0.75rem' }}>
                  <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem' }}>Account Holder</div>
                  <div>{vendor.bankDetails.accountHolderName}</div>
                </div>
                <div style={{ marginBottom: '0.75rem' }}>
                  <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem' }}>Routing / Sort Code</div>
                  <div style={{ fontFamily: 'monospace' }}>{vendor.bankDetails.routingNumber}</div>
                </div>
                <div style={{ marginBottom: '1rem' }}>
                  <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem' }}>Account Number</div>
                  <div style={{ fontFamily: 'monospace', fontWeight: 600, letterSpacing: '1px' }}>
                    {vendor.bankDetails.maskedAccountNumber}
                  </div>
                </div>
              </div>
            ) : (
              <p style={{ color: 'var(--color-text-secondary)', fontSize: '0.85rem', fontStyle: 'italic' }}>
                No banking disbursement credentials configured.
              </p>
            )}
          </div>

          {vendor.bankDetails && (
            <button
              className="btn btn-outline"
              onClick={handleRevealBankDetails}
              disabled={revealingBank}
              style={{ width: '100%', fontSize: '0.85rem', marginTop: '1rem' }}
              id="btn-reveal-bank"
            >
              {revealingBank ? 'Decrypting...' : '🔒 Reveal Full Bank Details'}
            </button>
          )}
        </div>
      </div>

      {/* Compliance & Regulatory Documentation Section */}
      <div className="card" style={{ background: 'var(--color-surface)', padding: '1.25rem', borderRadius: '6px', border: '1px solid var(--color-border)' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1rem' }}>
          <div>
            <h2 style={{ fontSize: '1.1rem', margin: 0 }}>Compliance & Regulatory Credentials</h2>
            <p style={{ margin: '0.25rem 0 0', color: 'var(--color-text-secondary)', fontSize: '0.8rem' }}>
              Tax forms, commercial insurance certifications, and governance documents (FR-VEN-003, 004, 005).
            </p>
          </div>
        </div>

        {complianceDocs.length === 0 ? (
          <div style={{ textAlign: 'center', padding: '2rem', color: 'var(--color-text-secondary)' }}>
            No compliance documentation submitted by this vendor yet.
          </div>
        ) : (
          <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Type</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Document Title</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Doc Number</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Expiration Date</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Verification</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)', textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {complianceDocs.map((doc) => (
                <tr key={doc.id} style={{ borderBottom: '1px solid var(--color-border)' }}>
                  <td style={{ padding: '0.6rem 0.75rem', fontWeight: 600 }}>{doc.documentType}</td>
                  <td style={{ padding: '0.6rem 0.75rem' }}>{doc.documentName}</td>
                  <td style={{ padding: '0.6rem 0.75rem', fontFamily: 'monospace' }}>{doc.documentNumber || '—'}</td>
                  <td style={{ padding: '0.6rem 0.75rem' }}>
                    {doc.expiryDate ? (
                      <span style={{ color: doc.isExpired ? '#dc2626' : 'inherit', fontWeight: doc.isExpired ? 600 : 'normal' }}>
                        {doc.expiryDate} {doc.isExpired ? '(EXPIRED)' : ''}
                      </span>
                    ) : (
                      'No Expiry'
                    )}
                  </td>
                  <td style={{ padding: '0.6rem 0.75rem' }}>
                    <StatusBadge status={doc.verificationStatus} />
                  </td>
                  <td style={{ padding: '0.6rem 0.75rem', textAlign: 'right' }}>
                    <div style={{ display: 'inline-flex', gap: '0.5rem' }}>
                      {doc.verificationStatus !== 'VERIFIED' && (
                        <button
                          className="btn btn-sm btn-outline"
                          onClick={() => handleVerifyDoc(doc.id, 'VERIFIED')}
                          style={{ fontSize: '0.75rem', padding: '0.2rem 0.5rem', color: '#166534' }}
                        >
                          Verify
                        </button>
                      )}
                      {doc.verificationStatus !== 'REJECTED' && (
                        <button
                          className="btn btn-sm btn-outline"
                          onClick={() => handleVerifyDoc(doc.id, 'REJECTED')}
                          style={{ fontSize: '0.75rem', padding: '0.2rem 0.5rem', color: '#991b1b' }}
                        >
                          Reject
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {/* Modal: Decrypted Bank Details */}
      {showBankModal && decryptedBank && (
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
              maxWidth: '480px',
              boxShadow: '0 20px 25px -5px rgba(0,0,0,0.1)',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.75rem' }}>
              <span style={{ fontSize: '1.25rem' }}>🔒</span>
              <h2 style={{ margin: 0, fontSize: '1.2rem' }}>Decrypted Banking Credentials</h2>
            </div>
            <div className="alert alert-warning" style={{ background: '#fef3c7', color: '#92400e', padding: '0.6rem 0.8rem', borderRadius: '4px', fontSize: '0.75rem', marginBottom: '1rem' }}>
              <strong>Audit Notice:</strong> This decryption event has been recorded in the immutable audit ledger with your user identity and timestamp (FR-AUD-001).
            </div>

            <div style={{ display: 'grid', gap: '0.75rem', fontSize: '0.9rem', marginBottom: '1.5rem' }}>
              <div>
                <span style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', display: 'block' }}>Financial Institution</span>
                <strong>{decryptedBank.bankName}</strong>
              </div>
              <div>
                <span style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', display: 'block' }}>Account Holder Name</span>
                <strong>{decryptedBank.accountHolderName}</strong>
              </div>
              <div>
                <span style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', display: 'block' }}>Routing Transit Number (ABA)</span>
                <code style={{ fontSize: '1rem', background: 'var(--color-bg-secondary)', padding: '0.2rem 0.4rem', borderRadius: '4px' }}>
                  {decryptedBank.routingNumber}
                </code>
              </div>
              <div>
                <span style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', display: 'block' }}>Full Account Number</span>
                <code style={{ fontSize: '1.1rem', fontWeight: 600, color: '#1e40af', background: '#eff6ff', padding: '0.3rem 0.5rem', borderRadius: '4px', letterSpacing: '1px' }}>
                  {decryptedBank.accountNumber}
                </code>
              </div>
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
              <button
                className="btn btn-primary"
                onClick={() => {
                  setShowBankModal(false);
                  setDecryptedBank(null);
                }}
              >
                Close & Clear Buffer
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Update Vendor Status */}
      {showStatusModal && (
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
              maxWidth: '480px',
              boxShadow: '0 20px 25px -5px rgba(0,0,0,0.1)',
            }}
          >
            <h2 style={{ margin: '0 0 0.5rem', fontSize: '1.25rem' }}>
              {targetStatus === 'SUSPENDED' ? 'Suspend Supplier' : 'Activate Supplier'}
            </h2>
            <p style={{ margin: '0 0 1rem', color: 'var(--color-text-secondary)', fontSize: '0.85rem' }}>
              {targetStatus === 'SUSPENDED'
                ? 'Suspending this supplier will immediately revoke their ability to participate in RFQs, receive purchase orders, and fulfill transactions.'
                : 'Activating this supplier will permit approved transactions and purchase orders.'}
            </p>

            <form onSubmit={handleUpdateStatus}>
              <div style={{ marginBottom: '1.25rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Governance Reason / Audit Comment *
                </label>
                <textarea
                  required
                  rows={3}
                  placeholder="State the justification for this commercial counterparty transition..."
                  value={statusReason}
                  onChange={(e) => setStatusReason(e.target.value)}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'inherit' }}
                />
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                <button
                  type="button"
                  className="btn btn-outline"
                  onClick={() => setShowStatusModal(false)}
                  disabled={updatingStatus}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className={targetStatus === 'SUSPENDED' ? 'btn btn-danger' : 'btn btn-primary'}
                  disabled={updatingStatus}
                >
                  {updatingStatus ? 'Updating...' : `Confirm ${targetStatus}`}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
