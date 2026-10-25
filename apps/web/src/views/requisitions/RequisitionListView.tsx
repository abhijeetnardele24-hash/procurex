import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { requisitionApi } from '../../api/requisitionApi';
import { organizationApi } from '../../api/organizationApi';
import { Requisition, Department } from '../../types';
import { ControlStrip } from '../../components/layout/ControlStrip';
import { StatusBadge } from '../../components/common/StatusBadge';
import { Plus, Search, Filter, RefreshCw, Eye, Edit2 } from 'lucide-react';

export const RequisitionListView: React.FC = () => {

  const [requisitions, setRequisitions] = useState<Requisition[]>([]);
  const [departments, setDepartments] = useState<Department[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [totalElements, setTotalElements] = useState<number>(0);
  const [page, setPage] = useState<number>(0);
  const size = 15;

  // Search & filter states (FR-REQ-012)
  const [refNumber, setRefNumber] = useState<string>('');
  const [status, setStatus] = useState<string>('');
  const [departmentId, setDepartmentId] = useState<string>('');
  const [minAmount, setMinAmount] = useState<string>('');
  const [maxAmount, setMaxAmount] = useState<string>('');

  const loadData = async () => {
    setLoading(true);
    try {
      const res = await requisitionApi.search({
        refNumber: refNumber || undefined,
        status: status || undefined,
        departmentId: departmentId || undefined,
        minAmount: minAmount ? parseFloat(minAmount) : undefined,
        maxAmount: maxAmount ? parseFloat(maxAmount) : undefined,
        page,
        size,
      });
      setRequisitions(res.content || []);
      setTotalElements(res.totalElements || 0);
    } catch (err) {
      console.error('Failed to load requisitions', err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    organizationApi.listDepartments().then(setDepartments).catch(() => {});
  }, []);

  useEffect(() => {
    loadData();
  }, [page, status, departmentId]);

  const handleFilterSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setPage(0);
    loadData();
  };

  const handleClearFilters = () => {
    setRefNumber('');
    setStatus('');
    setDepartmentId('');
    setMinAmount('');
    setMaxAmount('');
    setPage(0);
  };

  return (
    <div>
      <ControlStrip
        title="Purchase Requisitions"
        subtitle="Manage and track procurement requests across department workflows"
        badge={<span className="badge bg-secondary-subtle text-secondary">{totalElements} Total</span>}
        actions={
          <Link to="/requisitions/new" className="btn btn-primary d-flex align-items-center gap-2">
            <Plus size={16} />
            <span>Create Requisition</span>
          </Link>
        }
        breadcrumbs={[{ label: 'ProcureX' }, { label: 'Requisitions' }]}
      />

      <div className="container-fluid px-4">
        {/* Search & Filter Bar (FR-REQ-012) */}
        <div className="card border-0 shadow-sm mb-4">
          <div className="card-body p-3">
            <form onSubmit={handleFilterSubmit} className="row g-2 align-items-center">
              <div className="col-12 col-md-3">
                <div className="input-group input-group-sm">
                  <span className="input-group-text bg-white border-end-0 text-muted">
                    <Search size={14} />
                  </span>
                  <input
                    type="text"
                    className="form-control border-start-0"
                    placeholder="Search by reference #..."
                    value={refNumber}
                    onChange={(e) => setRefNumber(e.target.value)}
                  />
                </div>
              </div>

              <div className="col-6 col-md-2">
                <select
                  className="form-select form-select-sm"
                  value={status}
                  onChange={(e) => setStatus(e.target.value)}
                >
                  <option value="">All Statuses</option>
                  <option value="DRAFT">Draft</option>
                  <option value="SUBMITTED">Submitted</option>
                  <option value="APPROVED">Approved</option>
                  <option value="REJECTED">Rejected</option>
                  <option value="RETURNED_FOR_CORRECTION">Returned for Correction</option>
                  <option value="CANCELLED">Cancelled</option>
                </select>
              </div>

              <div className="col-6 col-md-2">
                <select
                  className="form-select form-select-sm"
                  value={departmentId}
                  onChange={(e) => setDepartmentId(e.target.value)}
                >
                  <option value="">All Departments</option>
                  {departments.map((d) => (
                    <option key={d.id} value={d.id}>
                      {d.name}
                    </option>
                  ))}
                </select>
              </div>

              <div className="col-6 col-md-2">
                <input
                  type="number"
                  className="form-control form-control-sm"
                  placeholder="Min Amount ($)"
                  value={minAmount}
                  onChange={(e) => setMinAmount(e.target.value)}
                />
              </div>

              <div className="col-6 col-md-2">
                <input
                  type="number"
                  className="form-control form-control-sm"
                  placeholder="Max Amount ($)"
                  value={maxAmount}
                  onChange={(e) => setMaxAmount(e.target.value)}
                />
              </div>

              <div className="col-12 col-md-1 d-flex gap-1">
                <button type="submit" className="btn btn-sm btn-secondary flex-grow-1" title="Apply filter">
                  <Filter size={14} />
                </button>
                <button
                  type="button"
                  className="btn btn-sm btn-outline-secondary"
                  onClick={handleClearFilters}
                  title="Reset filter"
                >
                  <RefreshCw size={14} />
                </button>
              </div>
            </form>
          </div>
        </div>

        {/* Requisitions Table */}
        <div className="card border-0 shadow-sm">
          <div className="table-responsive">
            <table className="table table-hover align-middle mb-0" style={{ fontSize: '0.875rem' }}>
              <thead className="table-light text-uppercase small text-muted border-bottom">
                <tr>
                  <th scope="col" className="ps-4">Reference #</th>
                  <th scope="col">Title</th>
                  <th scope="col">Department</th>
                  <th scope="col">Required By</th>
                  <th scope="col" className="text-end">Total Amount</th>
                  <th scope="col">Version</th>
                  <th scope="col">Status</th>
                  <th scope="col" className="text-end pe-4">Actions</th>
                </tr>
              </thead>
              <tbody>
                {loading ? (
                  <tr>
                    <td colSpan={8} className="text-center py-5 text-muted">
                      <div className="spinner-border spinner-border-sm text-primary me-2" role="status" />
                      Loading purchase requisitions...
                    </td>
                  </tr>
                ) : requisitions.length === 0 ? (
                  <tr>
                    <td colSpan={8} className="text-center py-5 text-muted">
                      No purchase requisitions found matching the current filters.
                    </td>
                  </tr>
                ) : (
                  requisitions.map((req) => (
                    <tr key={req.id}>
                      <td className="ps-4 font-monospace fw-bold text-primary">
                        <Link to={`/requisitions/${req.id}`} className="text-decoration-none">
                          {req.requisitionNumber}
                        </Link>
                      </td>
                      <td className="fw-medium text-dark">{req.title}</td>
                      <td className="text-secondary">{req.departmentName || 'Engineering'}</td>
                      <td className="text-muted">{req.requiredByDate}</td>
                      <td className="text-end fw-semibold text-dark font-monospace">
                        ${Number(req.totalAmount).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                      </td>
                      <td>
                        <span className="badge bg-light text-muted border">v{req.version}</span>
                      </td>
                      <td>
                        <StatusBadge status={req.status} />
                      </td>
                      <td className="text-end pe-4">
                        <div className="btn-group btn-group-sm">
                          <Link
                            to={`/requisitions/${req.id}`}
                            className="btn btn-outline-secondary"
                            title="View Details"
                          >
                            <Eye size={14} />
                          </Link>
                          {(req.status === 'DRAFT' || req.status === 'RETURNED_FOR_CORRECTION') && (
                            <Link
                              to={`/requisitions/${req.id}/edit`}
                              className="btn btn-outline-primary"
                              title="Edit Requisition"
                            >
                              <Edit2 size={14} />
                            </Link>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>

          {/* Pagination */}
          <div className="card-footer bg-white border-top d-flex align-items-center justify-content-between py-2 px-4">
            <span className="small text-muted">
              Showing Page {page + 1} of {Math.ceil(totalElements / size) || 1}
            </span>
            <div className="btn-group btn-group-sm">
              <button
                className="btn btn-outline-secondary"
                disabled={page === 0}
                onClick={() => setPage((p) => p - 1)}
              >
                Previous
              </button>
              <button
                className="btn btn-outline-secondary"
                disabled={(page + 1) * size >= totalElements}
                onClick={() => setPage((p) => p + 1)}
              >
                Next
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
