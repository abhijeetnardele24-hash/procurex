import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { poApi, PurchaseOrderSummary, PoStatus, CreateStandalonePoPayload } from '../../api/poApi';
import { StatusBadge } from '../../components/common/StatusBadge';
import {
  Search,
  ShoppingCart,
  Plus,
  Clock,
  AlertTriangle,
} from 'lucide-react';

export const PurchaseOrderListView: React.FC = () => {
  const { hasRole } = useAuth();
  const isAdmin = hasRole('ADMINISTRATOR');
  const isVendor = hasRole('VENDOR_USER') && !isAdmin;

  const [orders, setOrders] = useState<PurchaseOrderSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [searchQuery, setSearchQuery] = useState('');

  // Modal State for Standalone PO
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [createSubmitting, setCreateSubmitting] = useState(false);
  const [createError, setCreateError] = useState<string | null>(null);

  const [newPo, setNewPo] = useState<CreateStandalonePoPayload>({
    vendorId: '',
    currency: 'USD',
    paymentTerms: 'Net 30',
    deliveryTerms: 'FOB Destination',
    shippingAddress: 'Primary Receiving Dock, Building A',
    billingAddress: 'Accounts Payable Dept',
    promisedDeliveryDate: '',
    taxAmount: 0,
    shippingAmount: 0,
    lines: [
      {
        description: '',
        quantity: 1,
        unitOfMeasure: 'UNIT',
        unitPrice: 0,
      },
    ],
  });

  const loadOrders = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const filter = statusFilter === 'ALL' ? undefined : (statusFilter as PoStatus);
      const data = await poApi.list(filter);
      setOrders(data);
    } catch (err: any) {
      setError(err?.message || 'Failed to load purchase orders');
    } finally {
      setLoading(false);
    }
  }, [statusFilter]);

  useEffect(() => {
    loadOrders();
  }, [loadOrders]);

  const handleCreatePo = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newPo.vendorId || newPo.lines.length === 0) {
      setCreateError('Please select a vendor and at least one line item.');
      return;
    }

    try {
      setCreateSubmitting(true);
      setCreateError(null);
      await poApi.createStandalone(newPo);
      setShowCreateModal(false);
      loadOrders();
    } catch (err: any) {
      setCreateError(err?.message || 'Failed to create purchase order');
    } finally {
      setCreateSubmitting(false);
    }
  };

  const filteredOrders = orders.filter((po) => {
    const q = searchQuery.toLowerCase();
    return (
      po.poNumber.toLowerCase().includes(q) ||
      po.vendorName.toLowerCase().includes(q)
    );
  });

  return (
    <div className="container-fluid py-4">
      {/* Header */}
      <div className="d-flex align-items-center justify-content-between mb-4">
        <div>
          <h2 className="mb-1 fw-bold text-dark d-flex align-items-center gap-2">
            <ShoppingCart className="text-primary" size={26} />
            Purchase Orders
          </h2>
          <p className="text-muted mb-0 small">
            {isVendor
              ? 'Purchase orders issued to your vendor organization.'
              : 'Enterprise purchase orders, vendor acknowledgements, and receiving tracking.'}
          </p>
        </div>

        {isAdmin && (
          <button
            type="button"
            className="btn btn-primary d-inline-flex align-items-center gap-2"
            onClick={() => setShowCreateModal(true)}
          >
            <Plus size={16} /> Create Purchase Order
          </button>
        )}
      </div>

      {error && (
        <div className="alert alert-danger alert-dismissible fade show" role="alert">
          <AlertTriangle size={18} className="me-2" />
          {error}
          <button type="button" className="btn-close" onClick={() => setError(null)} />
        </div>
      )}

      {/* Filter and Search Bar */}
      <div className="card shadow-sm border-0 mb-4">
        <div className="card-body p-3">
          <div className="row g-3 align-items-center">
            <div className="col-md-5">
              <div className="input-group">
                <span className="input-group-text bg-white border-end-0">
                  <Search size={16} className="text-muted" />
                </span>
                <input
                  type="text"
                  className="form-control border-start-0"
                  placeholder="Search by PO number or vendor..."
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                />
              </div>
            </div>

            <div className="col-md-7 d-flex flex-wrap gap-2 justify-content-md-end">
              {[
                { label: 'All', val: 'ALL' },
                { label: 'Pending Approval', val: 'PENDING_APPROVAL' },
                { label: 'Approved', val: 'APPROVED' },
                { label: 'Issued', val: 'ISSUED' },
                { label: 'Acknowledged', val: 'ACKNOWLEDGED' },
                { label: 'Completed', val: 'COMPLETED' },
                { label: 'Cancelled', val: 'CANCELLED' },
              ].map((tab) => (
                <button
                  key={tab.val}
                  type="button"
                  className={`btn btn-sm ${
                    statusFilter === tab.val
                      ? 'btn-dark'
                      : 'btn-outline-secondary'
                  }`}
                  onClick={() => setStatusFilter(tab.val)}
                >
                  {tab.label}
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>

      {/* Orders Table */}
      <div className="card shadow-sm border-0">
        <div className="table-responsive">
          <table className="table table-hover align-middle mb-0">
            <thead className="table-light small text-uppercase">
              <tr>
                <th style={{ width: '150px' }}>PO Number</th>
                <th>Vendor Organization</th>
                <th>Status</th>
                <th style={{ width: '100px' }}>Revision</th>
                <th className="text-end" style={{ width: '150px' }}>Total Amount</th>
                <th style={{ width: '150px' }}>Promised Delivery</th>
                <th style={{ width: '130px' }}>Created</th>
                <th className="text-end" style={{ width: '100px' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={8} className="text-center py-5">
                    <div className="spinner-border text-primary" role="status" />
                    <div className="text-muted small mt-2">Loading purchase orders...</div>
                  </td>
                </tr>
              ) : filteredOrders.length === 0 ? (
                <tr>
                  <td colSpan={8} className="text-center py-5 text-muted">
                    No purchase orders found matching criteria.
                  </td>
                </tr>
              ) : (
                filteredOrders.map((po) => (
                  <tr key={po.id}>
                    <td>
                      <Link to={`/orders/${po.id}`} className="fw-bold text-primary">
                        {po.poNumber}
                      </Link>
                    </td>
                    <td>
                      <div className="fw-semibold text-dark">{po.vendorName}</div>
                    </td>
                    <td>
                      <StatusBadge status={po.status} />
                    </td>
                    <td>
                      <span className="badge bg-secondary">r{po.revision}</span>
                    </td>
                    <td className="text-end fw-bold">
                      ${Number(po.totalAmount).toFixed(2)} {po.currency}
                    </td>
                    <td>
                      {po.promisedDeliveryDate ? (
                        <span className="small text-dark d-flex align-items-center gap-1">
                          <Clock size={13} className="text-muted" />
                          {po.promisedDeliveryDate}
                        </span>
                      ) : (
                        <span className="text-muted small">-</span>
                      )}
                    </td>
                    <td className="text-muted small">
                      {new Date(po.createdAt).toLocaleDateString()}
                    </td>
                    <td className="text-end">
                      <Link
                        to={`/orders/${po.id}`}
                        className="btn btn-sm btn-outline-primary"
                      >
                        View
                      </Link>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
      {/* Create Standalone PO Modal */}
      {showCreateModal && (
        <div className="modal show d-block" tabIndex={-1} style={{ background: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog modal-lg">
            <div className="modal-content">
              <form onSubmit={handleCreatePo}>
                <div className="modal-header">
                  <h5 className="modal-title fw-bold">Create Direct Purchase Order</h5>
                  <button
                    type="button"
                    className="btn-close"
                    onClick={() => setShowCreateModal(false)}
                  />
                </div>
                <div className="modal-body">
                  {createError && (
                    <div className="alert alert-danger py-2 small mb-3">{createError}</div>
                  )}

                  <div className="row g-3 mb-3">
                    <div className="col-md-6">
                      <label className="form-label small fw-semibold">Vendor ID *</label>
                      <input
                        type="text"
                        className="form-control"
                        required
                        placeholder="Vendor UUID..."
                        value={newPo.vendorId}
                        onChange={(e) => setNewPo({ ...newPo, vendorId: e.target.value })}
                      />
                    </div>
                    <div className="col-md-6">
                      <label className="form-label small fw-semibold">Currency</label>
                      <input
                        type="text"
                        className="form-control"
                        value={newPo.currency}
                        onChange={(e) => setNewPo({ ...newPo, currency: e.target.value })}
                      />
                    </div>
                    <div className="col-md-6">
                      <label className="form-label small fw-semibold">Payment Terms</label>
                      <input
                        type="text"
                        className="form-control"
                        value={newPo.paymentTerms}
                        onChange={(e) => setNewPo({ ...newPo, paymentTerms: e.target.value })}
                      />
                    </div>
                    <div className="col-md-6">
                      <label className="form-label small fw-semibold">Promised Delivery Date</label>
                      <input
                        type="date"
                        className="form-control"
                        value={newPo.promisedDeliveryDate}
                        onChange={(e) => setNewPo({ ...newPo, promisedDeliveryDate: e.target.value })}
                      />
                    </div>
                    <div className="col-12">
                      <label className="form-label small fw-semibold">Shipping Address</label>
                      <input
                        type="text"
                        className="form-control"
                        value={newPo.shippingAddress}
                        onChange={(e) => setNewPo({ ...newPo, shippingAddress: e.target.value })}
                      />
                    </div>
                  </div>

                  <h6 className="fw-bold mb-2">Line Items</h6>
                  {newPo.lines.map((line, idx) => (
                    <div key={idx} className="row g-2 mb-2 align-items-center">
                      <div className="col-md-6">
                        <input
                          type="text"
                          className="form-control form-control-sm"
                          placeholder="Item Description *"
                          required
                          value={line.description}
                          onChange={(e) => {
                            const val = e.target.value;
                            setNewPo((prev) => {
                              const lines = [...prev.lines];
                              lines[idx] = { ...lines[idx], description: val };
                              return { ...prev, lines };
                            });
                          }}
                        />
                      </div>
                      <div className="col-md-3">
                        <input
                          type="number"
                          step="1"
                          min="0.0001"
                          className="form-control form-control-sm"
                          placeholder="Quantity"
                          required
                          value={line.quantity}
                          onChange={(e) => {
                            const val = parseFloat(e.target.value) || 0;
                            setNewPo((prev) => {
                              const lines = [...prev.lines];
                              lines[idx] = { ...lines[idx], quantity: val };
                              return { ...prev, lines };
                            });
                          }}
                        />
                      </div>
                      <div className="col-md-3">
                        <input
                          type="number"
                          step="0.01"
                          min="0"
                          className="form-control form-control-sm"
                          placeholder="Unit Price ($)"
                          required
                          value={line.unitPrice}
                          onChange={(e) => {
                            const val = parseFloat(e.target.value) || 0;
                            setNewPo((prev) => {
                              const lines = [...prev.lines];
                              lines[idx] = { ...lines[idx], unitPrice: val };
                              return { ...prev, lines };
                            });
                          }}
                        />
                      </div>
                    </div>
                  ))}
                </div>
                <div className="modal-footer">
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
                    {createSubmitting ? 'Creating...' : 'Create Purchase Order'}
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
