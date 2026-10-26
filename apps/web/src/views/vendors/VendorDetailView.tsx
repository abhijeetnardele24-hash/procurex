import React, { useEffect, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { vendorApi } from '../../api/vendorApi';
import { Vendor, VendorComplianceDoc } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ControlStrip } from '../../components/layout/ControlStrip';
import {
  ArrowLeft,
  Building2,
  Lock,
  AlertTriangle,
  AlertCircle,
  CheckCircle2,
  X,
  CreditCard,
  FileCheck,
} from 'lucide-react';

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
    // eslint-disable-next-line react-hooks/exhaustive-deps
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
      <div className="view-container">
        <div className="surface-card p-5 text-center text-muted">
          Loading commercial vendor profile...
        </div>
      </div>
    );
  }

  if (!vendor) {
    return (
      <div className="view-container">
        <div className="surface-card p-5 text-center">
          <h3 className="fw-semibold text-dark">Vendor not found</h3>
          <button className="btn-px btn-px-primary mt-3" onClick={() => navigate('/vendors')}>
            <ArrowLeft size={16} /> Back to directory
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="view-container">
      <ControlStrip
        breadcrumbs={['ProcureX', 'Vendors', vendor.legalName]}
        title={vendor.legalName}
        actions={
          <div className="d-flex align-items-center gap-2">
            <button
              onClick={() => navigate('/vendors')}
              className="btn-px btn-px-ghost btn-px-sm"
            >
              <ArrowLeft size={14} className="me-1" /> Directory
            </button>
            {vendor.status === 'ACTIVE' ? (
              <button
                className="btn-px btn-px-danger btn-px-sm"
                onClick={() => {
                  setTargetStatus('SUSPENDED');
                  setShowStatusModal(true);
                }}
                id="btn-suspend-vendor"
              >
                Suspend vendor
              </button>
            ) : (
              <button
                className="btn-px btn-px-primary btn-px-sm"
                onClick={() => {
                  setTargetStatus('ACTIVE');
                  setShowStatusModal(true);
                }}
                id="btn-activate-vendor"
              >
                Activate vendor
              </button>
            )}
          </div>
        }
      />

      {error && (
        <div className="alert-px alert-px-danger mb-4" role="alert">
          <AlertCircle size={18} className="me-2 text-danger flex-shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {success && (
        <div className="alert-px alert-px-success mb-4" role="status">
          <CheckCircle2 size={18} className="me-2 text-success flex-shrink-0" />
          <span>{success}</span>
        </div>
      )}

      {/* Suspended Warning Banner */}
      {vendor.status === 'SUSPENDED' && (
        <div className="alert-px alert-px-warning mb-4 d-flex align-items-start gap-2">
          <AlertTriangle size={18} className="mt-0.5 flex-shrink-0 text-warning" />
          <div>
            <div className="fw-semibold">Vendor is suspended (FR-VEN-010)</div>
            <div className="small">
              All commercial transactions, quotation invitations, and purchase order awards for this vendor are strictly blocked by the system.
            </div>
          </div>
        </div>
      )}

      {/* Main Grid: Master Data & Bank Details */}
      <div className="row g-4 mb-4">
        {/* Master Commercial Information */}
        <div className="col-lg-8 col-md-12">
          <div className="surface-card p-4 h-100">
            <div className="d-flex justify-content-between align-items-center pb-2 mb-3 border-bottom">
              <h4 className="fw-semibold text-dark mb-0 d-flex align-items-center gap-2">
                <Building2 size={18} className="text-primary" /> Commercial entity master
              </h4>
              <div className="d-flex align-items-center gap-2">
                <span className="font-monospace small text-muted">
                  {vendor.vendorCode}
                </span>
                <StatusBadge status={vendor.status} />
              </div>
            </div>

            <div className="row g-3">
              <div className="col-sm-6">
                <div className="text-muted small">Trade name (DBA)</div>
                <div className="fw-medium text-dark">{vendor.tradeName || '—'}</div>
              </div>
              <div className="col-sm-6">
                <div className="text-muted small">Tax identifier / EIN / VAT</div>
                <div className="fw-semibold font-monospace text-dark">{vendor.taxId || '—'}</div>
              </div>
              <div className="col-sm-6">
                <div className="text-muted small">Business structure</div>
                <div className="fw-medium text-dark">{vendor.businessStructure || 'Corporation'}</div>
              </div>
              <div className="col-sm-6">
                <div className="text-muted small">Operating currency</div>
                <div className="fw-semibold text-dark">{vendor.currency}</div>
              </div>
              <div className="col-sm-6">
                <div className="text-muted small">Payment terms</div>
                <div className="fw-medium text-dark">{vendor.paymentTerms}</div>
              </div>
              <div className="col-sm-6">
                <div className="text-muted small">Primary contact email</div>
                <div className="fw-medium text-dark font-monospace small">{vendor.contactEmail}</div>
              </div>
              <div className="col-sm-6">
                <div className="text-muted small">Contact phone</div>
                <div className="fw-medium text-dark">{vendor.contactPhone || '—'}</div>
              </div>
              <div className="col-sm-6">
                <div className="text-muted small">Onboarding date</div>
                <div className="fw-medium text-dark">
                  {new Date(vendor.createdAt).toLocaleDateString()}
                </div>
              </div>
            </div>
          </div>
        </div>

        {/* Encrypted Bank Details Card */}
        <div className="col-lg-4 col-md-12">
          <div className="surface-card p-4 h-100 d-flex flex-column justify-content-between">
            <div>
              <div className="d-flex justify-content-between align-items-center pb-2 mb-3 border-bottom">
                <h4 className="fw-semibold text-dark mb-0 d-flex align-items-center gap-2">
                  <CreditCard size={18} className="text-primary" /> Banking & settlement
                </h4>
                <span className="badge-px badge-px-neutral font-monospace small">
                  AES-256-GCM
                </span>
              </div>

              {vendor.bankDetails ? (
                <div className="small">
                  <div className="mb-2">
                    <div className="text-muted">Bank name</div>
                    <div className="fw-semibold text-dark">{vendor.bankDetails.bankName}</div>
                  </div>
                  <div className="mb-2">
                    <div className="text-muted">Account holder</div>
                    <div className="text-dark">{vendor.bankDetails.accountHolderName}</div>
                  </div>
                  <div className="mb-2">
                    <div className="text-muted">Routing / sort code</div>
                    <div className="font-monospace text-dark">{vendor.bankDetails.routingNumber}</div>
                  </div>
                  <div className="mb-3">
                    <div className="text-muted">Account number</div>
                    <div className="font-monospace fw-semibold text-dark">
                      {vendor.bankDetails.maskedAccountNumber}
                    </div>
                  </div>
                </div>
              ) : (
                <p className="text-muted small fst-italic">
                  No banking disbursement credentials configured.
                </p>
              )}
            </div>

            {vendor.bankDetails && (
              <button
                className="btn-px btn-px-secondary w-100 mt-3"
                onClick={handleRevealBankDetails}
                disabled={revealingBank}
                id="btn-reveal-bank"
              >
                <Lock size={14} className="me-1" />
                {revealingBank ? 'Decrypting...' : 'Reveal full bank details'}
              </button>
            )}
          </div>
        </div>
      </div>

      {/* Compliance & Regulatory Documentation Section */}
      <div className="surface-card p-4 mb-4">
        <div className="d-flex justify-content-between align-items-center pb-2 mb-3 border-bottom">
          <div>
            <h4 className="fw-semibold text-dark mb-0 d-flex align-items-center gap-2">
              <FileCheck size={18} className="text-primary" /> Compliance & regulatory credentials
            </h4>
            <p className="text-muted small mb-0 mt-1">
              Tax forms, commercial insurance certifications, and governance documents (FR-VEN-003..005).
            </p>
          </div>
        </div>

        {complianceDocs.length === 0 ? (
          <div className="p-4 text-center text-muted small">
            No compliance documentation submitted by this vendor yet.
          </div>
        ) : (
          <div className="table-enterprise-container">
            <div className="table-scroll">
              <table className="table-enterprise">
                <thead>
                  <tr>
                    <th style={{ width: '130px' }}>Type</th>
                    <th>Document title</th>
                    <th style={{ width: '140px' }}>Doc number</th>
                    <th style={{ width: '140px' }}>Expiration date</th>
                    <th style={{ width: '130px' }}>Verification</th>
                    <th style={{ width: '130px', textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {complianceDocs.map((doc) => (
                    <tr key={doc.id}>
                      <td className="fw-semibold text-dark">{doc.documentType}</td>
                      <td>{doc.documentName}</td>
                      <td>
                        <span className="font-monospace small text-muted">
                          {doc.documentNumber || '—'}
                        </span>
                      </td>
                      <td>
                        {doc.expiryDate ? (
                          <span className={doc.isExpired ? 'text-danger fw-semibold' : 'text-muted small'}>
                            {doc.expiryDate} {doc.isExpired ? '(Expired)' : ''}
                          </span>
                        ) : (
                          <span className="text-muted small">No expiry</span>
                        )}
                      </td>
                      <td>
                        <StatusBadge status={doc.verificationStatus} />
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <div className="d-inline-flex gap-1">
                          {doc.verificationStatus !== 'VERIFIED' && (
                            <button
                              className="btn-px btn-px-sm btn-px-ghost text-success"
                              onClick={() => handleVerifyDoc(doc.id, 'VERIFIED')}
                            >
                              Verify
                            </button>
                          )}
                          {doc.verificationStatus !== 'REJECTED' && (
                            <button
                              className="btn-px btn-px-sm btn-px-ghost text-danger"
                              onClick={() => handleVerifyDoc(doc.id, 'REJECTED')}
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
            </div>
          </div>
        )}
      </div>

      {/* Modal: Decrypted Bank Details */}
      {showBankModal && decryptedBank && (
        <div className="modal-backdrop-px">
          <div className="modal-card-px" style={{ maxWidth: '480px' }}>
            <div className="d-flex justify-content-between align-items-center pb-2 mb-3 border-bottom">
              <h3 className="modal-title-px mb-0 d-flex align-items-center gap-2">
                <Lock size={18} className="text-primary" /> Decrypted banking credentials
              </h3>
              <button
                className="btn-px btn-px-ghost btn-px-sm"
                onClick={() => {
                  setShowBankModal(false);
                  setDecryptedBank(null);
                }}
              >
                <X size={16} />
              </button>
            </div>

            <div className="alert-px alert-px-warning mb-3">
              <strong>Audit notice:</strong> This decryption event has been recorded in the immutable audit ledger with your user identity and timestamp (FR-AUD-001).
            </div>

            <div className="d-grid gap-2 small mb-4">
              <div className="p-2 rounded bg-surface-subtle border">
                <span className="text-muted d-block small">Financial institution</span>
                <strong className="text-dark">{decryptedBank.bankName}</strong>
              </div>
              <div className="p-2 rounded bg-surface-subtle border">
                <span className="text-muted d-block small">Account holder name</span>
                <strong className="text-dark">{decryptedBank.accountHolderName}</strong>
              </div>
              <div className="p-2 rounded bg-surface-subtle border">
                <span className="text-muted d-block small">Routing transit number (ABA)</span>
                <span className="font-monospace fw-semibold text-dark">{decryptedBank.routingNumber}</span>
              </div>
              <div className="p-2 rounded bg-surface-subtle border">
                <span className="text-muted d-block small">Full account number</span>
                <span className="font-monospace fw-bold text-primary fs-6">{decryptedBank.accountNumber}</span>
              </div>
            </div>

            <div className="d-flex justify-content-end">
              <button
                className="btn-px btn-px-primary"
                onClick={() => {
                  setShowBankModal(false);
                  setDecryptedBank(null);
                }}
              >
                Close & clear buffer
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Update Vendor Status */}
      {showStatusModal && (
        <div className="modal-backdrop-px">
          <div className="modal-card-px" style={{ maxWidth: '480px' }}>
            <div className="modal-header-px mb-3">
              <h3 className="modal-title-px">
                {targetStatus === 'SUSPENDED' ? 'Suspend supplier' : 'Activate supplier'}
              </h3>
              <p className="text-muted small mb-0">
                {targetStatus === 'SUSPENDED'
                  ? 'Suspending this supplier will immediately revoke their ability to participate in RFQs, receive purchase orders, and fulfill transactions.'
                  : 'Activating this supplier will permit approved transactions and purchase orders.'}
              </p>
            </div>

            <form onSubmit={handleUpdateStatus}>
              <div className="mb-4">
                <label className="form-label-px">
                  Governance reason / audit comment *
                </label>
                <textarea
                  required
                  rows={3}
                  placeholder="State the justification for this commercial counterparty transition..."
                  value={statusReason}
                  onChange={(e) => setStatusReason(e.target.value)}
                  className="form-control-px"
                />
              </div>

              <div className="d-flex justify-content-end gap-2">
                <button
                  type="button"
                  className="btn-px btn-px-ghost"
                  onClick={() => setShowStatusModal(false)}
                  disabled={updatingStatus}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className={targetStatus === 'SUSPENDED' ? 'btn-px btn-px-danger' : 'btn-px btn-px-primary'}
                  disabled={updatingStatus}
                >
                  {updatingStatus ? 'Updating...' : `Confirm ${targetStatus.toLowerCase()}`}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
