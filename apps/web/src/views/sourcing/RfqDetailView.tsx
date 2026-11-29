import React, { useState, useEffect, useCallback } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { rfqApi, RfqDetail, RfqClarification } from '../../api/rfqApi';
import { quotationApi, QuotationSummary } from '../../api/quotationApi';
import { vendorApi } from '../../api/vendorApi';
import { Vendor } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ModalDialog } from '../../components/common/ModalDialog';
import {
  Clock,
  FileText,
  Send,
  MessageSquare,
  ArrowLeft,
  CheckCircle,
  AlertTriangle,
  UserPlus,
  Award,
} from 'lucide-react';

export const RfqDetailView: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { hasRole } = useAuth();
  const isAdmin = hasRole('ADMINISTRATOR');
  const isVendor = hasRole('VENDOR_USER') && !isAdmin;

  const [rfq, setRfq] = useState<RfqDetail | null>(null);
  const [clarifications, setClarifications] = useState<RfqClarification[]>([]);
  const [quotations, setQuotations] = useState<QuotationSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [activeTab, setActiveTab] = useState<'lines' | 'vendors' | 'quotations' | 'clarifications'>('lines');

  // Modals
  const [showExtendModal, setShowExtendModal] = useState(false);
  const [newDeadline, setNewDeadline] = useState('');
  const [extendReason, setExtendReason] = useState('');
  const [extending, setExtending] = useState(false);

  const [showClarificationModal, setShowClarificationModal] = useState(false);
  const [clarSubject, setClarSubject] = useState('');
  const [clarMessage, setClarMessage] = useState('');
  const [clarBroadcast, setClarBroadcast] = useState(true);
  const [postingClar, setPostingClar] = useState(false);

  const [showInviteModal, setShowInviteModal] = useState(false);
  const [availableVendors, setAvailableVendors] = useState<Vendor[]>([]);
  const [loadingVendors, setLoadingVendors] = useState(false);
  const [vendorLoadError, setVendorLoadError] = useState<string | null>(null);
  const [selectedVendorIds, setSelectedVendorIds] = useState<string[]>([]);
  const [invitingVendors, setInvitingVendors] = useState(false);

  const [actionError, setActionError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);

  const handleOpenInviteModal = async () => {
    setShowInviteModal(true);
    setSelectedVendorIds([]);
    setVendorLoadError(null);
    setLoadingVendors(true);
    try {
      const vendors = await vendorApi.listVendors('APPROVED');
      const approved = vendors.filter((v) => v.status === 'APPROVED');
      setAvailableVendors(approved);
    } catch (err: any) {
      setVendorLoadError(err?.message || 'Failed to load approved suppliers.');
      setAvailableVendors([]);
    } finally {
      setLoadingVendors(false);
    }
  };

  const handleToggleVendorSelection = (vendorId: string) => {
    setSelectedVendorIds((prev) =>
      prev.includes(vendorId) ? prev.filter((item) => item !== vendorId) : [...prev, vendorId]
    );
  };

  const handleInviteSelectedVendors = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id || selectedVendorIds.length === 0) return;
    setInvitingVendors(true);
    setActionError(null);
    setVendorLoadError(null);
    try {
      const updated = await rfqApi.inviteVendors(id, selectedVendorIds);
      setRfq(updated);
      setShowInviteModal(false);
      setSelectedVendorIds([]);
      setActionSuccess(`Invited ${selectedVendorIds.length} approved supplier(s) to this RFQ.`);
    } catch (err: any) {
      setVendorLoadError(err?.message || 'Failed to invite selected suppliers.');
    } finally {
      setInvitingVendors(false);
    }
  };

  const loadData = useCallback(async () => {
    if (!id) return;
    setLoading(true);
    setError(null);
    try {
      const data = await rfqApi.getById(id);
      setRfq(data);
      const clars = await rfqApi.getClarifications(id);
      setClarifications(clars);
      const quotes = await quotationApi.listByRfq(id);
      setQuotations(quotes);
    } catch (err: any) {
      setError(err.message || 'Failed to load RFQ');
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handlePublish = async () => {
    if (!id) return;
    setActionError(null);
    try {
      const updated = await rfqApi.publish(id);
      setRfq(updated);
      setActionSuccess('RFQ successfully published and opened for vendor quotations.');
    } catch (err: any) {
      setActionError(err.message || 'Failed to publish RFQ');
    }
  };

  const handleExtendDeadline = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id) return;
    setActionError(null);
    setExtending(true);
    try {
      const deadlineIso = new Date(newDeadline).toISOString();
      const updated = await rfqApi.extendDeadline(id, deadlineIso, extendReason);
      setRfq(updated);
      setShowExtendModal(false);
      setActionSuccess('RFQ response deadline extended.');
    } catch (err: any) {
      setActionError(err.message || 'Failed to extend deadline');
    } finally {
      setExtending(false);
    }
  };

  const handlePostClarification = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id) return;
    setActionError(null);
    setPostingClar(true);
    try {
      await rfqApi.addClarification(id, clarSubject, clarMessage, clarBroadcast);
      setShowClarificationModal(false);
      setClarSubject('');
      setClarMessage('');
      const clars = await rfqApi.getClarifications(id);
      setClarifications(clars);
      setActionSuccess('Clarification message broadcast to invited vendors.');
    } catch (err: any) {
      setActionError(err.message || 'Failed to post clarification');
    } finally {
      setPostingClar(false);
    }
  };

  const handleCloseRfq = async () => {
    if (!id) return;
    setActionError(null);
    try {
      const updated = await rfqApi.updateStatus(id, 'CLOSED', 'Procurement closed sourcing event');
      setRfq(updated);
      setActionSuccess('RFQ closed. You may now evaluate vendor quotations.');
    } catch (err: any) {
      setActionError(err.message || 'Failed to close RFQ');
    }
  };

  const handleStartEvaluation = async () => {
    if (!id) return;
    setActionError(null);
    try {
      const updated = await rfqApi.unsealBids(id);
      setRfq(updated);
      setActionSuccess('RFQ bids unsealed and transitioned to EVALUATING.');
    } catch (err: any) {
      try {
        const updated = await rfqApi.updateStatus(id, 'EVALUATING', 'Commencing commercial evaluation');
        setRfq(updated);
        setActionSuccess('RFQ transitioned to EVALUATING.');
      } catch (fallbackErr: any) {
        setActionError(err.message || fallbackErr.message || 'Failed to transition to evaluation');
      }
    }
  };

  if (loading) {
    return (
      <div className="container py-5 text-center text-muted">
        <div className="spinner-border text-primary mb-2" role="status" />
        <div>Loading RFQ details...</div>
      </div>
    );
  }

  if (error || !rfq) {
    return (
      <div className="container py-5">
        <div className="alert alert-danger" role="alert">
          {error || 'RFQ not found'}
        </div>
        <Link to="/rfqs" className="btn btn-outline-dark">
          <ArrowLeft size={16} className="me-1" /> Back to RFQs
        </Link>
      </div>
    );
  }

  return (
    <div className="container-fluid px-4 py-4" style={{ maxWidth: 1400 }}>
      {/* Breadcrumb & Navigation */}
      <div className="mb-3">
        <Link to="/rfqs" className="text-decoration-none text-muted small d-inline-flex align-items-center gap-1">
          <ArrowLeft size={14} /> Back to Sourcing Events
        </Link>
      </div>

      {/* Header Card */}
      <div
        className="card mb-4 border-0 shadow-sm"
        style={{
          background: 'rgba(255, 255, 255, 0.95)',
          borderRadius: 16,
          border: '1px solid rgba(220, 210, 200, 0.4)',
        }}
      >
        <div className="card-body p-4">
          <div className="d-flex flex-wrap justify-content-between align-items-start gap-3">
            <div>
              <div className="d-flex align-items-center gap-3 mb-2">
                <span className="badge bg-dark text-white px-2 py-1" style={{ fontSize: '0.85rem' }}>
                  {rfq.rfqNumber}
                </span>
                <span className="badge bg-light text-muted border">v{rfq.version}</span>
                <StatusBadge status={rfq.status} />
              </div>
              <h2 className="h4 fw-bold text-dark mb-1">{rfq.title}</h2>
              {rfq.description && <p className="text-muted mb-2">{rfq.description}</p>}
              <div className="d-flex flex-wrap gap-4 text-muted small mt-2">
                <div>
                  <span className="text-secondary fw-semibold">Currency:</span> {rfq.currency}
                </div>
                <div>
                  <span className="text-secondary fw-semibold">Response Deadline:</span>{' '}
                  <span className="text-dark fw-bold">
                    {new Date(rfq.responseDeadline).toLocaleString()}
                  </span>
                </div>
                {rfq.issueDate && (
                  <div>
                    <span className="text-secondary fw-semibold">Issued:</span>{' '}
                    {new Date(rfq.issueDate).toLocaleDateString()}
                  </div>
                )}
              </div>
            </div>

            {/* Action Buttons */}
            <div className="d-flex flex-wrap gap-2">
              {isAdmin && rfq.status === 'DRAFT' && (
                <button
                  id="btn-publish-rfq"
                  className="btn btn-success d-inline-flex align-items-center gap-2"
                  onClick={handlePublish}
                >
                  <Send size={16} /> Publish & Open RFQ
                </button>
              )}

              {isAdmin && rfq.status === 'OPEN' && (
                <>
                  <button
                    className="btn btn-outline-dark d-inline-flex align-items-center gap-2"
                    onClick={() => setShowExtendModal(true)}
                  >
                    <Clock size={16} /> Extend Deadline
                  </button>
                  <button
                    className="btn btn-outline-primary d-inline-flex align-items-center gap-2"
                    onClick={() => setShowClarificationModal(true)}
                  >
                    <MessageSquare size={16} /> Post Clarification
                  </button>
                  <button
                    className="btn btn-warning d-inline-flex align-items-center gap-2"
                    onClick={handleCloseRfq}
                  >
                    <CheckCircle size={16} /> Close Sourcing Event
                  </button>
                </>
              )}

              {isAdmin && rfq.status === 'CLOSED' && (
                <button
                  id="btn-evaluate-rfq"
                  className="btn btn-primary d-inline-flex align-items-center gap-2"
                  onClick={handleStartEvaluation}
                >
                  <FileText size={16} /> Start Evaluation
                </button>
              )}

              {!isVendor && (rfq.status === 'EVALUATING' || rfq.status === 'AWARDED' || rfq.status === 'NO_AWARD') && (
                <Link
                  to={`/rfqs/${rfq.id}/evaluation`}
                  className="btn btn-outline-primary d-inline-flex align-items-center gap-2"
                >
                  <Award size={16} /> Evaluation & Scoring Matrix
                </Link>
              )}

              {isVendor && rfq.status === 'OPEN' && (
                <Link
                  to={`/quotations/new?rfqId=${rfq.id}`}
                  className="btn btn-primary d-inline-flex align-items-center gap-2"
                >
                  <Send size={16} /> Submit Quotation
                </Link>
              )}
            </div>
          </div>

          {actionSuccess && (
            <div className="alert alert-success mt-3 py-2 small d-flex align-items-center gap-2">
              <CheckCircle size={16} /> {actionSuccess}
            </div>
          )}
          {actionError && (
            <div className="alert alert-danger mt-3 py-2 small d-flex align-items-center gap-2">
              <AlertTriangle size={16} /> {actionError}
            </div>
          )}
        </div>

        {/* Tab Navigation */}
        <div className="card-footer bg-transparent border-top p-0 px-4">
          <ul className="nav nav-tabs border-0">
            <li className="nav-item">
              <button
                className={`nav-link border-0 border-bottom border-2 py-3 px-3 fw-semibold ${
                  activeTab === 'lines' ? 'border-primary text-primary active' : 'text-muted'
                }`}
                onClick={() => setActiveTab('lines')}
              >
                Line Items ({rfq.lines.length})
              </button>
            </li>
            {!isVendor && (
              <li className="nav-item">
                <button
                  className={`nav-link border-0 border-bottom border-2 py-3 px-3 fw-semibold ${
                    activeTab === 'vendors' ? 'border-primary text-primary active' : 'text-muted'
                  }`}
                  onClick={() => setActiveTab('vendors')}
                >
                  Invited Vendors ({(rfq.invitations || []).length})
                </button>
              </li>
            )}
            <li className="nav-item">
              <button
                className={`nav-link border-0 border-bottom border-2 py-3 px-3 fw-semibold ${
                  activeTab === 'quotations' ? 'border-primary text-primary active' : 'text-muted'
                }`}
                onClick={() => setActiveTab('quotations')}
              >
                Quotations ({quotations.length})
              </button>
            </li>
            <li className="nav-item">
              <button
                className={`nav-link border-0 border-bottom border-2 py-3 px-3 fw-semibold ${
                  activeTab === 'clarifications' ? 'border-primary text-primary active' : 'text-muted'
                }`}
                onClick={() => setActiveTab('clarifications')}
              >
                Clarifications & Q&A ({clarifications.length})
              </button>
            </li>
          </ul>
        </div>
      </div>

      {/* Tab 1: Line Items */}
      {activeTab === 'lines' && (
        <div
          className="card border-0 shadow-sm"
          style={{
            background: 'rgba(255, 255, 255, 0.95)',
            borderRadius: 12,
            border: '1px solid rgba(220, 210, 200, 0.4)',
          }}
        >
          <div className="card-body p-0">
            <div className="table-responsive">
              <table className="table table-hover align-middle mb-0">
                <thead className="table-light text-muted small text-uppercase">
                  <tr>
                    <th style={{ width: '8%' }}>#</th>
                    <th style={{ width: '45%' }}>Description & Specifications</th>
                    <th style={{ width: '15%' }}>Quantity</th>
                    <th style={{ width: '15%' }}>Unit</th>
                    <th style={{ width: '17%' }}>Target Price</th>
                  </tr>
                </thead>
                <tbody>
                  {rfq.lines.map((l) => (
                    <tr key={l.id}>
                      <td className="fw-bold text-muted">{l.lineNumber}</td>
                      <td>
                        <div className="fw-semibold text-dark">{l.description}</div>
                        {l.specifications && (
                          <div className="small text-muted">{l.specifications}</div>
                        )}
                      </td>
                      <td>
                        <span className="fw-bold">{l.quantity}</span>
                      </td>
                      <td>
                        <span className="badge bg-light text-dark border">{l.unitOfMeasure}</span>
                      </td>
                      <td>
                        {l.targetUnitPrice ? (
                          <span>
                            {rfq.currency} {l.targetUnitPrice.toFixed(2)}
                          </span>
                        ) : (
                          <span className="text-muted">—</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* Tab 2: Invited Vendors */}
      {activeTab === 'vendors' && !isVendor && (
        <div className="surface-card">
          <div className="card-body p-4">
            <div className="d-flex justify-content-between align-items-center mb-3">
              <h5 className="h6 fw-bold mb-0">Participating Suppliers</h5>
              {isAdmin && rfq.status !== 'CLOSED' && rfq.status !== 'AWARDED' && (
                <button
                  type="button"
                  className="btn-px btn-px-sm btn-px-secondary d-inline-flex align-items-center gap-1"
                  onClick={handleOpenInviteModal}
                >
                  <UserPlus size={14} /> Invite Supplier
                </button>
              )}
            </div>

            {(rfq.invitations || []).length === 0 ? (
              <div className="text-center py-4 text-muted">
                No vendors invited yet. Invite at least one approved vendor before publishing.
              </div>
            ) : (
              <div className="table-responsive">
                <table className="table table-hover align-middle mb-0">
                  <thead className="table-light text-muted small text-uppercase">
                    <tr>
                      <th>Vendor Name</th>
                      <th>Invitation Status</th>
                      <th>Invited At</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(rfq.invitations || []).map((inv) => (
                      <tr key={inv.id}>
                        <td>
                          <div className="fw-semibold text-dark">{inv.vendorName}</div>
                        </td>
                        <td>
                          <StatusBadge status={inv.status} />
                        </td>
                        <td className="text-muted small">
                          {new Date(inv.invitedAt).toLocaleDateString()}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Tab 3: Quotations */}
      {activeTab === 'quotations' && (
        <div
          className="card border-0 shadow-sm"
          style={{
            background: 'rgba(255, 255, 255, 0.95)',
            borderRadius: 12,
            border: '1px solid rgba(220, 210, 200, 0.4)',
          }}
        >
          <div className="card-body p-4">
            <div className="d-flex justify-content-between align-items-center mb-3">
              <div>
                <h5 className="h6 fw-bold mb-0">Vendor Quotations & Sealed Bids</h5>
                <p className="text-muted small mb-0">
                  Commercial bids submitted for this sourcing event. Sealed bids remain encrypted until opening.
                </p>
              </div>
              {isVendor && rfq.status === 'OPEN' && (
                <Link
                  to={`/quotations/new?rfqId=${rfq.id}`}
                  className="btn btn-sm btn-primary d-inline-flex align-items-center gap-1"
                >
                  <Send size={14} /> Prepare / Update Quotation
                </Link>
              )}
            </div>

            {quotations.length === 0 ? (
              <div className="text-center py-5 text-muted">
                No quotations submitted yet for this RFQ.
              </div>
            ) : (
              <div className="table-responsive">
                <table className="table table-hover align-middle mb-0">
                  <thead className="table-light text-muted small text-uppercase">
                    <tr>
                      <th>Quote Number</th>
                      <th>Vendor Organization</th>
                      <th>Version</th>
                      <th>Submitted At</th>
                      <th>Status</th>
                      <th className="text-end">Total Amount</th>
                      <th className="text-end">Action</th>
                    </tr>
                  </thead>
                  <tbody>
                    {quotations.map((q) => (
                      <tr key={q.id}>
                        <td>
                          <span className="fw-bold">{q.quotationNumber}</span>
                          {q.isLate && (
                            <span className="badge bg-warning text-dark ms-2 small">Late</span>
                          )}
                        </td>
                        <td>
                          <div className="fw-semibold text-dark">{q.vendorName}</div>
                        </td>
                        <td>
                          <span className="badge bg-secondary">v{q.version}</span>
                        </td>
                        <td className="text-muted small">
                          {q.submittedAt ? new Date(q.submittedAt).toLocaleString() : 'Draft'}
                        </td>
                        <td>
                          <StatusBadge status={q.status} />
                        </td>
                        <td className="text-end fw-bold">
                          {q.totalAmount != null ? `$${Number(q.totalAmount).toFixed(2)}` : (
                            <span className="text-muted fst-italic">[Sealed Bid]</span>
                          )}
                        </td>
                        <td className="text-end">
                          <Link
                            to={`/quotations/${q.id}`}
                            className="btn btn-sm btn-outline-primary"
                          >
                            View
                          </Link>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Tab 4: Clarifications */}
      {activeTab === 'clarifications' && (
        <div
          className="card border-0 shadow-sm"
          style={{
            background: 'rgba(255, 255, 255, 0.95)',
            borderRadius: 12,
            border: '1px solid rgba(220, 210, 200, 0.4)',
          }}
        >
          <div className="card-body p-4">
            <div className="d-flex justify-content-between align-items-center mb-3">
              <div>
                <h5 className="h6 fw-bold mb-0">Clarification Q&A Channel</h5>
                <p className="text-muted small mb-0">
                  Formal questions and answers communicated during the sourcing window.
                </p>
              </div>
              {isAdmin && rfq.status === 'OPEN' && (
                <button
                  className="btn btn-sm btn-primary d-inline-flex align-items-center gap-1"
                  onClick={() => setShowClarificationModal(true)}
                >
                  <MessageSquare size={14} /> Post Q&A
                </button>
              )}
            </div>

            {clarifications.length === 0 ? (
              <div className="text-center py-4 text-muted">
                No clarification messages published for this event.
              </div>
            ) : (
              <div className="d-flex flex-column gap-3">
                {clarifications.map((c) => (
                  <div
                    key={c.id}
                    className="p-3 rounded-3 border"
                    style={{ background: '#FAF9F6' }}
                  >
                    <div className="d-flex justify-content-between align-items-center mb-1">
                      <div className="fw-bold text-dark">{c.subject}</div>
                      <span className="text-muted small">
                        {new Date(c.createdAt).toLocaleString()}
                      </span>
                    </div>
                    <div className="text-dark small mb-2">{c.message}</div>
                    <div className="d-flex gap-2">
                      <span className="badge bg-light text-muted border">
                        {c.isBroadcast ? 'Broadcast to All Vendors' : 'Direct Supplier Notice'}
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Invite Eligible Suppliers Modal */}
      <ModalDialog
        isOpen={showInviteModal}
        title="Invite Eligible Suppliers"
        subtitle="Only APPROVED suppliers can be invited to participate in this RFQ."
        onClose={() => setShowInviteModal(false)}
        closeDisabled={invitingVendors}
        maxWidth="620px"
      >
        <form onSubmit={handleInviteSelectedVendors}>
          {vendorLoadError && (
            <div className="alert-px alert-px-danger py-2 small mb-3" role="alert">
              {vendorLoadError}
            </div>
          )}

          {loadingVendors ? (
            <div className="text-center py-4 text-muted small">
              Loading approved suppliers...
            </div>
          ) : (() => {
            const alreadyInvited = new Set((rfq.invitations || []).map((inv) => inv.vendorId));
            const eligible = availableVendors.filter((v) => !alreadyInvited.has(v.id));

            if (availableVendors.length === 0) {
              return (
                <div className="alert-px alert-px-warning py-3 small mb-0">
                  No approved suppliers are currently registered in the vendor directory.
                </div>
              );
            }

            if (eligible.length === 0) {
              return (
                <div className="alert-px alert-px-info py-3 small mb-0">
                  All {availableVendors.length} approved supplier(s) have already been invited to this RFQ.
                </div>
              );
            }

            return (
              <div className="d-flex flex-column gap-2 mb-3" style={{ maxHeight: '320px', overflowY: 'auto' }}>
                {eligible.map((vendor) => {
                  const checked = selectedVendorIds.includes(vendor.id);
                  return (
                    <label
                      key={vendor.id}
                      className="surface-subtle p-3 d-flex align-items-start gap-3"
                      style={{ cursor: 'pointer', borderColor: checked ? 'var(--px-pine-primary, #195C4A)' : undefined }}
                    >
                      <input
                        type="checkbox"
                        aria-label={`Select vendor ${vendor.legalName || vendor.name || vendor.vendorCode}`}
                        className="form-check-input mt-1"
                        checked={checked}
                        onChange={() => handleToggleVendorSelection(vendor.id)}
                      />
                      <div className="flex-grow-1">
                        <div className="fw-semibold text-dark">
                          {vendor.legalName || vendor.name}{' '}
                          <span className="text-muted small">({vendor.vendorCode})</span>
                        </div>
                        <div className="small text-muted">
                          {vendor.primaryContactEmail || vendor.contactEmail || 'No email on file'}
                        </div>
                      </div>
                      <StatusBadge status={vendor.status} />
                    </label>
                  );
                })}
              </div>
            );
          })()}

          <div className="d-flex justify-content-end gap-2 pt-3 border-top">
            <button
              type="button"
              className="btn-px btn-px-sm btn-px-secondary"
              onClick={() => setShowInviteModal(false)}
              disabled={invitingVendors}
            >
              Cancel
            </button>
            <button
              type="submit"
              className="btn-px btn-px-sm btn-px-primary"
              disabled={invitingVendors || loadingVendors || selectedVendorIds.length === 0}
            >
              {invitingVendors
                ? 'Inviting...'
                : `Invite Selected (${selectedVendorIds.length})`}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Extend Deadline Modal */}
      <ModalDialog
        isOpen={showExtendModal}
        title="Extend Response Deadline"
        onClose={() => setShowExtendModal(false)}
        closeDisabled={extending}
      >
        <form onSubmit={handleExtendDeadline}>
          <div className="mb-3">
            <span className="form-label-px d-block">Current Deadline</span>
            <div className="text-muted small tabular-nums">
              {new Date(rfq.responseDeadline).toLocaleString()}
            </div>
          </div>
          <div className="mb-3">
            <label htmlFor="rfq-new-deadline" className="form-label-px">New Extended Deadline *</label>
            <input
              id="rfq-new-deadline"
              type="datetime-local"
              className="form-control-px"
              required
              value={newDeadline}
              onChange={(e) => setNewDeadline(e.target.value)}
            />
          </div>
          <div className="mb-3">
            <label htmlFor="rfq-extend-reason" className="form-label-px">Reason for Extension *</label>
            <textarea
              id="rfq-extend-reason"
              className="form-control-px"
              rows={2}
              required
              placeholder="e.g. Additional time requested by prospective bidders..."
              value={extendReason}
              onChange={(e) => setExtendReason(e.target.value)}
            />
          </div>
          <div className="d-flex justify-content-end gap-2 pt-2 border-top">
            <button
              type="button"
              className="btn-px btn-px-sm btn-px-secondary"
              onClick={() => setShowExtendModal(false)}
              disabled={extending}
            >
              Cancel
            </button>
            <button type="submit" className="btn-px btn-px-sm btn-px-primary" disabled={extending}>
              {extending ? 'Updating...' : 'Confirm Extension'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Clarification Modal */}
      <ModalDialog
        isOpen={showClarificationModal}
        title="Post Clarification / Notice"
        onClose={() => setShowClarificationModal(false)}
        closeDisabled={postingClar}
      >
        <form onSubmit={handlePostClarification}>
          <div className="mb-3">
            <label htmlFor="rfq-clar-subject" className="form-label-px">Subject *</label>
            <input
              id="rfq-clar-subject"
              type="text"
              className="form-control-px"
              required
              placeholder="e.g. Clarification regarding technical specs"
              value={clarSubject}
              onChange={(e) => setClarSubject(e.target.value)}
            />
          </div>
          <div className="mb-3">
            <label htmlFor="rfq-clar-message" className="form-label-px">Message *</label>
            <textarea
              id="rfq-clar-message"
              className="form-control-px"
              rows={4}
              required
              placeholder="Detail the answer or amendment instructions clearly..."
              value={clarMessage}
              onChange={(e) => setClarMessage(e.target.value)}
            />
          </div>
          <div className="form-check mb-3">
            <input
              className="form-check-input"
              type="checkbox"
              id="checkBroadcast"
              checked={clarBroadcast}
              onChange={(e) => setClarBroadcast(e.target.checked)}
            />
            <label className="form-check-label small" htmlFor="checkBroadcast">
              Broadcast to all invited suppliers
            </label>
          </div>
          <div className="d-flex justify-content-end gap-2 pt-2 border-top">
            <button
              type="button"
              className="btn-px btn-px-sm btn-px-secondary"
              onClick={() => setShowClarificationModal(false)}
              disabled={postingClar}
            >
              Cancel
            </button>
            <button type="submit" className="btn-px btn-px-sm btn-px-primary" disabled={postingClar}>
              {postingClar ? 'Posting...' : 'Publish Message'}
            </button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
