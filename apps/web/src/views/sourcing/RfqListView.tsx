import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { rfqApi, RfqSummary, RfqStatus, CreateRfqPayload } from '../../api/rfqApi';
import { StatusBadge } from '../../components/common/StatusBadge';
import { Plus, Search, FileText, Building, Clock } from 'lucide-react';

export const RfqListView: React.FC = () => {
  const { hasRole } = useAuth();
  const isAdmin = hasRole('ADMINISTRATOR');
  const isVendor = hasRole('VENDOR_USER') && !isAdmin;

  const [rfqs, setRfqs] = useState<RfqSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [searchQuery, setSearchQuery] = useState('');

  // Modal State
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [createSubmitting, setCreateSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);

  const [newRfq, setNewRfq] = useState<CreateRfqPayload>({
    title: '',
    description: '',
    responseDeadline: '',
    currency: 'USD',
    deliveryRequirements: '',
    commercialTerms: '',
    lines: [
      { description: '', quantity: 1, unitOfMeasure: 'UNIT', targetUnitPrice: 0, specifications: '' },
    ],
  });

  const loadRfqs = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      if (isVendor) {
        const data = await rfqApi.listVendorRfqs();
        setRfqs(data);
      } else {
        const filter = statusFilter === 'ALL' ? undefined : (statusFilter as RfqStatus);
        const data = await rfqApi.list(filter, 0, 50);
        setRfqs(data.content);
      }
    } catch (err: any) {
      setError(err.message || 'Failed to load sourcing events');
    } finally {
      setLoading(false);
    }
  }, [statusFilter, isVendor]);

  useEffect(() => {
    loadRfqs();
  }, [loadRfqs]);

  const handleAddLine = () => {
    setNewRfq({
      ...newRfq,
      lines: [
        ...newRfq.lines,
        { description: '', quantity: 1, unitOfMeasure: 'UNIT', targetUnitPrice: 0, specifications: '' },
      ],
    });
  };

  const handleRemoveLine = (idx: number) => {
    if (newRfq.lines.length <= 1) return;
    setNewRfq({
      ...newRfq,
      lines: newRfq.lines.filter((_, i) => i !== idx),
    });
  };

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormError(null);
    setCreateSubmitting(true);

    try {
      const deadlineIso = new Date(newRfq.responseDeadline).toISOString();
      await rfqApi.create({
        ...newRfq,
        responseDeadline: deadlineIso,
      });
      setShowCreateModal(false);
      setNewRfq({
        title: '',
        description: '',
        responseDeadline: '',
        currency: 'USD',
        deliveryRequirements: '',
        commercialTerms: '',
        lines: [{ description: '', quantity: 1, unitOfMeasure: 'UNIT', targetUnitPrice: 0, specifications: '' }],
      });
      loadRfqs();
    } catch (err: any) {
      setFormError(err.message || 'Failed to create RFQ');
    } finally {
      setCreateSubmitting(false);
    }
  };

  const filteredRfqs = rfqs.filter((r) => {
    const query = searchQuery.toLowerCase();
    return (
      r.rfqNumber.toLowerCase().includes(query) ||
      r.title.toLowerCase().includes(query)
    );
  });

  return (
    <div className="container-fluid px-4 py-4" style={{ maxWidth: 1400 }}>
      {/* Header Bar */}
      <div className="d-flex flex-wrap justify-content-between align-items-center mb-4 gap-3">
        <div>
          <h1 className="h3 mb-1 text-dark fw-bold" style={{ fontFamily: 'var(--font-serif, serif)' }}>
            Sourcing & RFQ Events
          </h1>
          <p className="text-muted small mb-0">
            {isVendor
              ? 'View and respond to Requests for Quotation issued to your organization.'
              : 'Competitive bidding, vendor invitations, bid evaluation, and quotation management.'}
          </p>
        </div>

        {isAdmin && (
          <button
            id="btn-create-rfq"
            className="btn btn-primary d-flex align-items-center gap-2"
            onClick={() => setShowCreateModal(true)}
            style={{ borderRadius: 8, padding: '0.5rem 1rem' }}
          >
            <Plus size={16} />
            <span>New RFQ</span>
          </button>
        )}
      </div>

      {/* Control Strip */}
      <div
        className="card mb-4 border-0 shadow-sm"
        style={{
          background: 'rgba(255, 255, 255, 0.85)',
          backdropFilter: 'blur(8px)',
          borderRadius: 12,
          border: '1px solid rgba(220, 210, 200, 0.4)',
        }}
      >
        <div className="card-body p-3">
          <div className="row g-2 align-items-center">
            <div className="col-12 col-md-5">
              <div className="input-group">
                <span className="input-group-text bg-white border-end-0">
                  <Search size={16} className="text-muted" />
                </span>
                <input
                  type="text"
                  className="form-control border-start-0 ps-0"
                  placeholder="Search by RFQ number or title..."
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                />
              </div>
            </div>

            {!isVendor && (
              <div className="col-12 col-md-7 d-flex justify-content-md-end gap-2 flex-wrap">
                {['ALL', 'DRAFT', 'OPEN', 'CLOSED', 'EVALUATING', 'AWARDED'].map((st) => (
                  <button
                    key={st}
                    className={`btn btn-sm ${
                      statusFilter === st ? 'btn-dark' : 'btn-outline-secondary'
                    }`}
                    style={{ borderRadius: 20, fontSize: '0.75rem', fontWeight: 600 }}
                    onClick={() => setStatusFilter(st)}
                  >
                    {st}
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Error Banner */}
      {error && (
        <div className="alert alert-danger mb-4" role="alert">
          {error}
        </div>
      )}

      {/* Data Table */}
      <div
        className="card border-0 shadow-sm"
        style={{
          background: 'rgba(255, 255, 255, 0.95)',
          borderRadius: 12,
          border: '1px solid rgba(220, 210, 200, 0.4)',
        }}
      >
        <div className="card-body p-0">
          {loading ? (
            <div className="text-center py-5 text-muted">
              <div className="spinner-border text-primary mb-2" role="status" />
              <div>Loading sourcing events...</div>
            </div>
          ) : filteredRfqs.length === 0 ? (
            <div className="text-center py-5 text-muted">
              <FileText size={48} className="mb-3 text-secondary opacity-50" />
              <h5>No Sourcing Events Found</h5>
              <p className="small mb-0">
                {isVendor
                  ? 'Your company has not been invited to any open quotation requests yet.'
                  : 'Get started by creating a new Request for Quotation.'}
              </p>
            </div>
          ) : (
            <div className="table-responsive">
              <table className="table table-hover align-middle mb-0">
                <thead className="table-light text-muted small text-uppercase">
                  <tr>
                    <th style={{ width: '15%' }}>Reference</th>
                    <th style={{ width: '30%' }}>Title & Details</th>
                    <th style={{ width: '12%' }}>Status</th>
                    <th style={{ width: '15%' }}>Deadline</th>
                    <th style={{ width: '10%' }}>Scope</th>
                    <th style={{ width: '10%' }}>Vendors</th>
                    <th style={{ width: '8%' }} className="text-end pe-3">Action</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredRfqs.map((rfq) => (
                    <tr key={rfq.id}>
                      <td>
                        <Link to={`/rfqs/${rfq.id}`} className="fw-bold text-decoration-none text-dark">
                          {rfq.rfqNumber}
                        </Link>
                        <div className="small text-muted">v{rfq.version}</div>
                      </td>
                      <td>
                        <div className="fw-semibold text-dark">{rfq.title}</div>
                        <div className="small text-muted">{rfq.currency}</div>
                      </td>
                      <td>
                        <StatusBadge status={rfq.status} />
                      </td>
                      <td>
                        <div className="small text-dark d-flex align-items-center gap-1">
                          <Clock size={12} className="text-muted" />
                          <span>{new Date(rfq.responseDeadline).toLocaleDateString()}</span>
                        </div>
                        <div className="text-muted" style={{ fontSize: '0.75rem' }}>
                          {new Date(rfq.responseDeadline).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                        </div>
                      </td>
                      <td>
                        <span className="badge bg-light text-dark border">
                          {rfq.lineCount} {rfq.lineCount === 1 ? 'item' : 'items'}
                        </span>
                      </td>
                      <td>
                        <span className="badge bg-light text-dark border d-inline-flex align-items-center gap-1">
                          <Building size={11} />
                          <span>{rfq.invitedVendorCount}</span>
                        </span>
                      </td>
                      <td className="text-end pe-3">
                        <Link
                          to={`/rfqs/${rfq.id}`}
                          className="btn btn-sm btn-outline-dark"
                          style={{ borderRadius: 6 }}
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

      {/* Create RFQ Modal */}
      {showCreateModal && (
        <div className="modal show d-block" tabIndex={-1} style={{ background: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog modal-lg modal-dialog-centered modal-dialog-scrollable">
            <div className="modal-content border-0 shadow-lg" style={{ borderRadius: 16 }}>
              <div className="modal-header border-bottom">
                <h5 className="modal-title fw-bold">Create New Request for Quotation</h5>
                <button
                  type="button"
                  className="btn-close"
                  onClick={() => setShowCreateModal(false)}
                />
              </div>
              <form onSubmit={handleCreateSubmit}>
                <div className="modal-body p-4">
                  {formError && (
                    <div className="alert alert-danger py-2 small mb-3">{formError}</div>
                  )}

                  <div className="row g-3">
                    <div className="col-12">
                      <label className="form-label small fw-bold">RFQ Title *</label>
                      <input
                        type="text"
                        className="form-control"
                        required
                        placeholder="e.g. Enterprise Laptops Procurement 2026"
                        value={newRfq.title}
                        onChange={(e) => setNewRfq({ ...newRfq, title: e.target.value })}
                      />
                    </div>

                    <div className="col-12">
                      <label className="form-label small fw-bold">Description / Scope of Work</label>
                      <textarea
                        className="form-control"
                        rows={2}
                        placeholder="Detailed sourcing objectives and background..."
                        value={newRfq.description}
                        onChange={(e) => setNewRfq({ ...newRfq, description: e.target.value })}
                      />
                    </div>

                    <div className="col-md-6">
                      <label className="form-label small fw-bold">Response Deadline *</label>
                      <input
                        type="datetime-local"
                        className="form-control"
                        required
                        value={newRfq.responseDeadline}
                        onChange={(e) => setNewRfq({ ...newRfq, responseDeadline: e.target.value })}
                      />
                    </div>

                    <div className="col-md-6">
                      <label className="form-label small fw-bold">Currency *</label>
                      <select
                        className="form-select"
                        value={newRfq.currency}
                        onChange={(e) => setNewRfq({ ...newRfq, currency: e.target.value })}
                      >
                        <option value="USD">USD ($)</option>
                        <option value="EUR">EUR (€)</option>
                        <option value="GBP">GBP (£)</option>
                        <option value="INR">INR (₹)</option>
                      </select>
                    </div>

                    <div className="col-md-6">
                      <label className="form-label small fw-bold">Delivery Requirements</label>
                      <input
                        type="text"
                        className="form-control"
                        placeholder="e.g. FOB Destination, Austin TX"
                        value={newRfq.deliveryRequirements}
                        onChange={(e) => setNewRfq({ ...newRfq, deliveryRequirements: e.target.value })}
                      />
                    </div>

                    <div className="col-md-6">
                      <label className="form-label small fw-bold">Commercial Terms</label>
                      <input
                        type="text"
                        className="form-control"
                        placeholder="e.g. Net 30, warranty 12 months"
                        value={newRfq.commercialTerms}
                        onChange={(e) => setNewRfq({ ...newRfq, commercialTerms: e.target.value })}
                      />
                    </div>

                    {/* Line Items Builder */}
                    <div className="col-12 mt-4">
                      <div className="d-flex justify-content-between align-items-center mb-2">
                        <label className="form-label small fw-bold text-uppercase text-muted mb-0">
                          RFQ Line Items
                        </label>
                        <button
                          type="button"
                          className="btn btn-sm btn-outline-primary"
                          onClick={handleAddLine}
                        >
                          + Add Item
                        </button>
                      </div>

                      {newRfq.lines.map((line, idx) => (
                        <div key={idx} className="card p-3 mb-2 bg-light border-0" style={{ borderRadius: 8 }}>
                          <div className="row g-2">
                            <div className="col-md-6">
                              <input
                                type="text"
                                className="form-control form-control-sm"
                                placeholder="Item description *"
                                required
                                value={line.description}
                                onChange={(e) => {
                                  const updated = [...newRfq.lines];
                                  updated[idx].description = e.target.value;
                                  setNewRfq({ ...newRfq, lines: updated });
                                }}
                              />
                            </div>
                            <div className="col-md-2">
                              <input
                                type="number"
                                className="form-control form-control-sm"
                                placeholder="Qty *"
                                min="0.0001"
                                step="any"
                                required
                                value={line.quantity}
                                onChange={(e) => {
                                  const updated = [...newRfq.lines];
                                  updated[idx].quantity = parseFloat(e.target.value) || 0;
                                  setNewRfq({ ...newRfq, lines: updated });
                                }}
                              />
                            </div>
                            <div className="col-md-2">
                              <input
                                type="text"
                                className="form-control form-control-sm"
                                placeholder="Unit *"
                                required
                                value={line.unitOfMeasure}
                                onChange={(e) => {
                                  const updated = [...newRfq.lines];
                                  updated[idx].unitOfMeasure = e.target.value;
                                  setNewRfq({ ...newRfq, lines: updated });
                                }}
                              />
                            </div>
                            <div className="col-md-2 d-flex justify-content-end align-items-center">
                              {newRfq.lines.length > 1 && (
                                <button
                                  type="button"
                                  className="btn btn-sm btn-outline-danger"
                                  onClick={() => handleRemoveLine(idx)}
                                >
                                  Remove
                                </button>
                              )}
                            </div>
                          </div>
                        </div>
                      ))}
                    </div>
                  </div>
                </div>

                <div className="modal-footer border-top">
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => setShowCreateModal(false)}
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={createSubmitting}
                  >
                    {createSubmitting ? 'Creating...' : 'Save Draft RFQ'}
                  </button>
                </div>
              </form>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
