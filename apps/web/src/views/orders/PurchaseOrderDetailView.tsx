import React, { useState, useEffect } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import {
  poApi,
  PurchaseOrderDetail,
  UpdatePoPayload,
  PoLineInput,
} from '../../api/poApi';
import { StatusBadge } from '../../components/common/StatusBadge';
import {
  ArrowLeft,
  Printer,
  CheckCircle,
  AlertTriangle,
  Clock,
  Send,
  Ban,
  Edit,
  History,
  Building,
  MapPin,
} from 'lucide-react';

export const PurchaseOrderDetailView: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { hasRole } = useAuth();
  const isAdmin = hasRole('ADMINISTRATOR');
  const isApprover = hasRole('APPROVER');
  const isVendor = hasRole('VENDOR_USER') && !isAdmin;

  const [order, setOrder] = useState<PurchaseOrderDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);
  const [actionLoading, setActionLoading] = useState(false);

  // Modals
  const [showAckModal, setShowAckModal] = useState(false);
  const [ackRef, setAckRef] = useState('');
  const [ackDeliveryDate, setAckDeliveryDate] = useState('');

  const [showCancelModal, setShowCancelModal] = useState(false);
  const [cancelReason, setCancelReason] = useState('');

  const [showReviseModal, setShowReviseModal] = useState(false);
  const [revisionReason, setRevisionReason] = useState('');
  const [reviseLines, setReviseLines] = useState<PoLineInput[]>([]);

  useEffect(() => {
    loadOrder();
  }, [id]);

  const loadOrder = async () => {
    if (!id) return;
    try {
      setLoading(true);
      setError(null);
      const data = await poApi.getById(id);
      setOrder(data);
      setReviseLines(
        data.lines.map((l) => ({
          categoryId: l.categoryId,
          description: l.description,
          quantity: l.quantity,
          unitOfMeasure: l.unitOfMeasure,
          unitPrice: l.unitPrice,
        }))
      );
    } catch (err: any) {
      setError(err?.message || 'Failed to load purchase order');
    } finally {
      setLoading(false);
    }
  };

  const handleApprove = async () => {
    if (!id) return;
    try {
      setActionLoading(true);
      setError(null);
      const updated = await poApi.approve(id);
      setOrder(updated);
      setActionSuccess('Purchase order approved for issuance!');
    } catch (err: any) {
      setError(err?.message || 'Failed to approve purchase order');
    } finally {
      setActionLoading(false);
    }
  };

  const handleIssue = async () => {
    if (!id) return;
    try {
      setActionLoading(true);
      setError(null);
      const updated = await poApi.issue(id);
      setOrder(updated);
      setActionSuccess('Purchase order issued to supplier successfully!');
    } catch (err: any) {
      setError(err?.message || 'Failed to issue purchase order');
    } finally {
      setActionLoading(false);
    }
  };

  const handleAcknowledge = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id || !ackRef.trim()) return;

    try {
      setActionLoading(true);
      setError(null);
      const updated = await poApi.acknowledge(id, ackRef.trim(), ackDeliveryDate || undefined);
      setOrder(updated);
      setShowAckModal(false);
      setActionSuccess('Purchase order acknowledged with reference ' + ackRef);
    } catch (err: any) {
      setError(err?.message || 'Failed to acknowledge purchase order');
    } finally {
      setActionLoading(false);
    }
  };

  const handleCancel = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id || !cancelReason.trim()) return;

    try {
      setActionLoading(true);
      setError(null);
      const updated = await poApi.cancel(id, cancelReason.trim());
      setOrder(updated);
      setShowCancelModal(false);
      setActionSuccess('Purchase order cancelled.');
    } catch (err: any) {
      setError(err?.message || 'Failed to cancel purchase order');
    } finally {
      setActionLoading(false);
    }
  };

  const handleRevise = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id || !revisionReason.trim()) return;

    try {
      setActionLoading(true);
      setError(null);
      const payload: UpdatePoPayload = {
        revisionReason: revisionReason.trim(),
        lines: reviseLines,
      };
      const updated = await poApi.update(id, payload);
      setOrder(updated);
      setShowReviseModal(false);
      setActionSuccess('Change order applied! Revision incremented to r' + updated.revision);
    } catch (err: any) {
      setError(err?.message || 'Failed to revise purchase order');
    } finally {
      setActionLoading(false);
    }
  };

  if (loading) {
    return (
      <div className="p-4 text-center">
        <div className="spinner-border text-primary" role="status" />
        <p className="mt-2 text-muted">Loading purchase order details...</p>
      </div>
    );
  }

  if (!order) {
    return (
      <div className="container-fluid py-4">
        <div className="alert alert-warning">Purchase order not found.</div>
      </div>
    );
  }

  const isTerminal = order.status === 'COMPLETED' || order.status === 'CLOSED' || order.status === 'CANCELLED';

  return (
    <div className="container-fluid py-4">
      {/* Header */}
      <div className="d-flex align-items-center justify-content-between mb-4">
        <div className="d-flex align-items-center gap-3">
          <Link
            to="/orders"
            className="btn btn-outline-secondary btn-sm d-flex align-items-center gap-1"
          >
            <ArrowLeft size={16} /> Back to Orders
          </Link>
          <div>
            <div className="d-flex align-items-center gap-2">
              <h2 className="mb-0 fw-bold">{order.poNumber}</h2>
              <StatusBadge status={order.status} />
              <span className="badge bg-secondary">r{order.revision}</span>
            </div>
            <p className="text-muted small mb-0 mt-1">
              Supplier: <strong>{order.vendorName}</strong> (Tax ID: {order.vendorTaxId})
            </p>
          </div>
        </div>

        {/* Action Buttons */}
        <div className="d-flex align-items-center gap-2">
          <Link
            to={`/orders/${order.id}/print`}
            target="_blank"
            className="btn btn-outline-secondary d-flex align-items-center gap-1"
          >
            <Printer size={16} /> Print Document
          </Link>

          {(isAdmin || isApprover) && order.status === 'PENDING_APPROVAL' && (
            <button
              type="button"
              className="btn btn-success d-flex align-items-center gap-1"
              onClick={handleApprove}
              disabled={actionLoading}
            >
              <CheckCircle size={16} /> Approve PO
            </button>
          )}

          {isAdmin && order.status === 'APPROVED' && (
            <button
              type="button"
              className="btn btn-primary d-flex align-items-center gap-1"
              onClick={handleIssue}
              disabled={actionLoading}
            >
              <Send size={16} /> Issue to Vendor
            </button>
          )}

          {isVendor && order.status === 'ISSUED' && (
            <button
              type="button"
              className="btn btn-primary d-flex align-items-center gap-1"
              onClick={() => {
                setAckRef(`ACK-${order.poNumber}`);
                setShowAckModal(true);
              }}
              disabled={actionLoading}
            >
              <CheckCircle size={16} /> Acknowledge Order
            </button>
          )}

          {isAdmin && (order.status === 'ISSUED' || order.status === 'ACKNOWLEDGED') && (
            <button
              type="button"
              className="btn btn-outline-primary d-flex align-items-center gap-1"
              onClick={() => {
                setRevisionReason('');
                setShowReviseModal(true);
              }}
              disabled={actionLoading}
            >
              <Edit size={16} /> Change Order (Revise)
            </button>
          )}

          {isAdmin && !isTerminal && (
            <button
              type="button"
              className="btn btn-outline-danger d-flex align-items-center gap-1"
              onClick={() => {
                setCancelReason('');
                setShowCancelModal(true);
              }}
              disabled={actionLoading}
            >
              <Ban size={16} /> Cancel PO
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="alert alert-danger alert-dismissible fade show" role="alert">
          <AlertTriangle size={18} className="me-2" />
          {error}
          <button type="button" className="btn-close" onClick={() => setError(null)} />
        </div>
      )}

      {actionSuccess && (
        <div className="alert alert-success alert-dismissible fade show" role="alert">
          <CheckCircle size={18} className="me-2" />
          {actionSuccess}
          <button type="button" className="btn-close" onClick={() => setActionSuccess(null)} />
        </div>
      )}

      {order.cancellationReason && (
        <div className="alert alert-secondary">
          <h6 className="fw-bold mb-1">Order Cancelled</h6>
          <p className="mb-0 small">
            Reason: <em>{order.cancellationReason}</em>
          </p>
        </div>
      )}

      {/* Overview Cards */}
      <div className="row g-4 mb-4">
        <div className="col-md-3">
          <div className="card shadow-sm border-0 p-3">
            <span className="text-muted small">Total Order Value</span>
            <div className="fs-4 fw-bold text-success mt-1">
              ${Number(order.totalAmount).toFixed(2)} {order.currency}
            </div>
            <span className="text-muted small mt-1">
              Subtotal: ${Number(order.subtotal).toFixed(2)}
            </span>
          </div>
        </div>

        <div className="col-md-3">
          <div className="card shadow-sm border-0 p-3">
            <span className="text-muted small">Promised Delivery Date</span>
            <div className="fs-5 fw-bold text-dark mt-1 d-flex align-items-center gap-1">
              <Clock size={16} className="text-primary" />
              {order.promisedDeliveryDate || 'Not specified'}
            </div>
            <span className="text-muted small mt-1">Terms: {order.deliveryTerms || 'Standard'}</span>
          </div>
        </div>

        <div className="col-md-3">
          <div className="card shadow-sm border-0 p-3">
            <span className="text-muted small">Vendor Acknowledgement</span>
            <div className="fs-6 fw-bold text-dark mt-1">
              {order.vendorAcknowledgementRef ? (
                <span className="text-success d-flex align-items-center gap-1">
                  <CheckCircle size={16} /> {order.vendorAcknowledgementRef}
                </span>
              ) : (
                <span className="text-muted">Awaiting supplier ack</span>
              )}
            </div>
            {order.vendorAcknowledgedAt && (
              <span className="text-muted small mt-1">
                {new Date(order.vendorAcknowledgedAt).toLocaleDateString()}
              </span>
            )}
          </div>
        </div>

        <div className="col-md-3">
          <div className="card shadow-sm border-0 p-3">
            <span className="text-muted small">Payment Terms</span>
            <div className="fs-5 fw-bold text-dark mt-1">{order.paymentTerms}</div>
            <span className="text-muted small mt-1">Revision: r{order.revision}</span>
          </div>
        </div>
      </div>

      {/* Main Content Layout */}
      <div className="row g-4">
        {/* Left: Line Items */}
        <div className="col-lg-8">
          <div className="card shadow-sm border-0 mb-4">
            <div className="card-header bg-white py-3 border-bottom d-flex align-items-center justify-content-between">
              <h5 className="card-title mb-0 fw-semibold">Order Line Items</h5>
              <span className="badge bg-light text-dark">{order.lines.length} Lines</span>
            </div>
            <div className="table-responsive">
              <table className="table table-hover align-middle mb-0">
                <thead className="table-light small text-uppercase">
                  <tr>
                    <th style={{ width: '40px' }}>#</th>
                    <th>Item Description</th>
                    <th style={{ width: '100px' }} className="text-end">Quantity</th>
                    <th style={{ width: '80px' }}>Unit</th>
                    <th style={{ width: '130px' }} className="text-end">Unit Price</th>
                    <th style={{ width: '130px' }} className="text-end">Line Total</th>
                  </tr>
                </thead>
                <tbody>
                  {order.lines.map((line) => (
                    <tr key={line.id}>
                      <td className="fw-bold text-muted">{line.lineNumber}</td>
                      <td>
                        <div className="fw-semibold text-dark">{line.description}</div>
                      </td>
                      <td className="text-end fw-bold">{line.quantity}</td>
                      <td>
                        <span className="badge bg-light text-muted">{line.unitOfMeasure}</span>
                      </td>
                      <td className="text-end">${Number(line.unitPrice).toFixed(2)}</td>
                      <td className="text-end fw-bold">${Number(line.lineTotal).toFixed(2)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {/* Delivery & Billing Locations */}
          <div className="card shadow-sm border-0 mb-4">
            <div className="card-header bg-white py-3 border-bottom">
              <h5 className="card-title mb-0 fw-semibold d-flex align-items-center gap-2">
                <MapPin size={18} className="text-primary" /> Delivery & Billing Logistics
              </h5>
            </div>
            <div className="card-body">
              <div className="row g-3">
                <div className="col-md-6">
                  <label className="form-label small fw-semibold text-muted">Shipping Address</label>
                  <div className="p-3 bg-light rounded small">{order.shippingAddress}</div>
                </div>
                <div className="col-md-6">
                  <label className="form-label small fw-semibold text-muted">Billing Address</label>
                  <div className="p-3 bg-light rounded small">{order.billingAddress}</div>
                </div>
              </div>
            </div>
          </div>

          {/* Revisions History */}
          {order.revisions && order.revisions.length > 0 && (
            <div className="card shadow-sm border-0">
              <div className="card-header bg-white py-3 border-bottom">
                <h5 className="card-title mb-0 fw-semibold d-flex align-items-center gap-2">
                  <History size={18} className="text-primary" /> Revision & Change Order Audit
                </h5>
              </div>
              <div className="card-body p-0">
                <ul className="list-group list-group-flush">
                  {order.revisions.map((rev) => (
                    <li key={rev.id} className="list-group-item p-3">
                      <div className="d-flex justify-content-between align-items-center mb-1">
                        <span className="badge bg-dark">Revision r{rev.revisionNumber}</span>
                        <span className="text-muted small">
                          {new Date(rev.createdAt).toLocaleString()}
                        </span>
                      </div>
                      <div className="text-dark small mb-1">{rev.revisionReason}</div>
                      <div className="text-muted small">Authorized by: {rev.createdByName}</div>
                    </li>
                  ))}
                </ul>
              </div>
            </div>
          )}
        </div>

        {/* Right: Supplier & Commercial Summary */}
        <div className="col-lg-4">
          <div className="card shadow-sm border-0 mb-4">
            <div className="card-header bg-white py-3 border-bottom">
              <h5 className="card-title mb-0 fw-semibold d-flex align-items-center gap-2">
                <Building size={18} className="text-primary" /> Supplier Information
              </h5>
            </div>
            <div className="card-body">
              <h6 className="fw-bold mb-1">{order.vendorName}</h6>
              <div className="text-muted small mb-2">Tax ID: {order.vendorTaxId}</div>
              <div className="text-muted small mb-3">Email: {order.vendorContactEmail}</div>
              <hr />
              <div className="d-flex justify-content-between mb-1 small">
                <span className="text-muted">Payment Terms:</span>
                <span className="fw-semibold">{order.paymentTerms}</span>
              </div>
              <div className="d-flex justify-content-between small">
                <span className="text-muted">Delivery Terms:</span>
                <span className="fw-semibold">{order.deliveryTerms || 'FOB Destination'}</span>
              </div>
            </div>
          </div>

          <div className="card shadow-sm border-0">
            <div className="card-header bg-white py-3 border-bottom">
              <h5 className="card-title mb-0 fw-semibold">Financial Breakdown</h5>
            </div>
            <div className="card-body">
              <div className="d-flex justify-content-between mb-2">
                <span className="text-muted">Currency:</span>
                <span className="fw-semibold">{order.currency}</span>
              </div>
              <div className="d-flex justify-content-between mb-2">
                <span className="text-muted">Subtotal:</span>
                <span className="fw-semibold">${Number(order.subtotal).toFixed(2)}</span>
              </div>
              <div className="d-flex justify-content-between mb-2">
                <span className="text-muted">Tax Amount:</span>
                <span className="fw-semibold">${Number(order.taxAmount).toFixed(2)}</span>
              </div>
              <div className="d-flex justify-content-between mb-3">
                <span className="text-muted">Shipping & Freight:</span>
                <span className="fw-semibold">${Number(order.shippingAmount).toFixed(2)}</span>
              </div>
              <hr />
              <div className="d-flex justify-content-between align-items-center">
                <span className="fs-5 fw-bold">Total Order Value:</span>
                <span className="fs-4 fw-bold text-success">
                  ${Number(order.totalAmount).toFixed(2)}
                </span>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Acknowledge Modal */}
      {showAckModal && (
        <div className="modal show d-block" tabIndex={-1} style={{ background: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog">
            <div className="modal-content">
              <form onSubmit={handleAcknowledge}>
                <div className="modal-header">
                  <h5 className="modal-title fw-bold">Acknowledge Purchase Order</h5>
                  <button
                    type="button"
                    className="btn-close"
                    onClick={() => setShowAckModal(false)}
                  />
                </div>
                <div className="modal-body">
                  <p className="small text-muted mb-3">
                    Confirm acceptance of this order and provide your internal Sales Order reference.
                  </p>
                  <div className="mb-3">
                    <label className="form-label small fw-semibold">
                      Supplier Reference / Sales Order # *
                    </label>
                    <input
                      type="text"
                      className="form-control"
                      required
                      placeholder="e.g. SO-2026-9901"
                      value={ackRef}
                      onChange={(e) => setAckRef(e.target.value)}
                    />
                  </div>
                  <div className="mb-3">
                    <label className="form-label small fw-semibold">
                      Estimated Delivery Date
                    </label>
                    <input
                      type="date"
                      className="form-control"
                      value={ackDeliveryDate}
                      onChange={(e) => setAckDeliveryDate(e.target.value)}
                    />
                  </div>
                </div>
                <div className="modal-footer">
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => setShowAckModal(false)}
                  >
                    Cancel
                  </button>
                  <button type="submit" className="btn btn-primary" disabled={actionLoading}>
                    {actionLoading ? 'Confirming...' : 'Confirm Acknowledgement'}
                  </button>
                </div>
              </form>
            </div>
          </div>
        </div>
      )}

      {/* Cancel Modal */}
      {showCancelModal && (
        <div className="modal show d-block" tabIndex={-1} style={{ background: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog">
            <div className="modal-content">
              <form onSubmit={handleCancel}>
                <div className="modal-header">
                  <h5 className="modal-title text-danger fw-bold">Cancel Purchase Order</h5>
                  <button
                    type="button"
                    className="btn-close"
                    onClick={() => setShowCancelModal(false)}
                  />
                </div>
                <div className="modal-body">
                  <p className="small text-muted mb-3">
                    Cancelling this order is an irreversible procurement action and will be audited.
                  </p>
                  <label className="form-label small fw-semibold">Cancellation Reason *</label>
                  <textarea
                    rows={3}
                    className="form-control"
                    required
                    placeholder="Provide explicit operational rationale for order cancellation..."
                    value={cancelReason}
                    onChange={(e) => setCancelReason(e.target.value)}
                  />
                </div>
                <div className="modal-footer">
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => setShowCancelModal(false)}
                  >
                    Keep Order Active
                  </button>
                  <button
                    type="submit"
                    className="btn btn-danger"
                    disabled={actionLoading || !cancelReason.trim()}
                  >
                    {actionLoading ? 'Cancelling...' : 'Confirm Cancellation'}
                  </button>
                </div>
              </form>
            </div>
          </div>
        </div>
      )}

      {/* Revise / Change Order Modal */}
      {showReviseModal && (
        <div className="modal show d-block" tabIndex={-1} style={{ background: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog modal-lg">
            <div className="modal-content">
              <form onSubmit={handleRevise}>
                <div className="modal-header">
                  <h5 className="modal-title fw-bold">Material Change Order (Revision r{order.revision + 1})</h5>
                  <button
                    type="button"
                    className="btn-close"
                    onClick={() => setShowReviseModal(false)}
                  />
                </div>
                <div className="modal-body">
                  <p className="small text-muted mb-3">
                    Modifying line quantities or unit prices will increment the PO revision number
                    and preserve an immutable snapshot in audit history (FR-PO-009).
                  </p>
                  <div className="mb-3">
                    <label className="form-label small fw-semibold">Change Order Reason *</label>
                    <textarea
                      rows={2}
                      className="form-control"
                      required
                      placeholder="e.g. Scope adjustment, unit price renegotiation..."
                      value={revisionReason}
                      onChange={(e) => setRevisionReason(e.target.value)}
                    />
                  </div>

                  <h6 className="fw-bold mb-2">Revise Line Quantities & Unit Prices</h6>
                  <div className="table-responsive">
                    <table className="table table-sm table-bordered align-middle">
                      <thead className="table-light small">
                        <tr>
                          <th>Description</th>
                          <th style={{ width: '120px' }}>Quantity</th>
                          <th style={{ width: '140px' }}>Unit Price ($)</th>
                        </tr>
                      </thead>
                      <tbody>
                        {reviseLines.map((line, idx) => (
                          <tr key={idx}>
                            <td>{line.description}</td>
                            <td>
                              <input
                                type="number"
                                step="1"
                                min="0.0001"
                                className="form-control form-control-sm"
                                value={line.quantity}
                                onChange={(e) => {
                                  const val = parseFloat(e.target.value) || 0;
                                  setReviseLines((prev) => {
                                    const next = [...prev];
                                    next[idx] = { ...next[idx], quantity: val };
                                    return next;
                                  });
                                }}
                              />
                            </td>
                            <td>
                              <input
                                type="number"
                                step="0.01"
                                min="0"
                                className="form-control form-control-sm"
                                value={line.unitPrice}
                                onChange={(e) => {
                                  const val = parseFloat(e.target.value) || 0;
                                  setReviseLines((prev) => {
                                    const next = [...prev];
                                    next[idx] = { ...next[idx], unitPrice: val };
                                    return next;
                                  });
                                }}
                              />
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
                <div className="modal-footer">
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => setShowReviseModal(false)}
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={actionLoading || !revisionReason.trim()}
                  >
                    {actionLoading ? 'Saving Change Order...' : 'Authorize Change Order'}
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
