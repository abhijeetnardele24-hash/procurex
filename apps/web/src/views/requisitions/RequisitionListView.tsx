import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { requisitionApi } from '../../api/requisitionApi';
import { organizationApi } from '../../api/organizationApi';
import { Requisition, Department } from '../../types';
import { ControlStrip } from '../../components/layout/ControlStrip';
import { StatusBadge } from '../../components/common/StatusBadge';
import { Plus, Search, Filter, RefreshCw, Eye, Edit2 } from 'lucide-react';

export const RequisitionListView: React.FC = () => {
  const { hasRole, user } = useAuth();
  const canCreateOrEdit =
    typeof hasRole === 'function'
      ? hasRole('REQUESTER') || hasRole('ADMINISTRATOR')
      : Boolean(user?.roles?.some((r) => r === 'REQUESTER' || r === 'ADMINISTRATOR'));

  const [requisitions, setRequisitions] = useState<Requisition[]>([]);
  const [departments, setDepartments] = useState<Department[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);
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
    setError(null);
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
    } catch (err: any) {
      setError(err?.message || 'Failed to load requisitions. Please try again.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    organizationApi.listDepartments().then(setDepartments).catch(() => {});
  }, []);

  useEffect(() => {
    loadData();
    // eslint-disable-next-line react-hooks/exhaustive-deps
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
          canCreateOrEdit ? (
            <Link to="/requisitions/new" className="btn btn-primary d-flex align-items-center gap-2">
              <Plus size={16} />
              <span>Create Requisition</span>
            </Link>
          ) : undefined
        }
        breadcrumbs={[{ label: 'ProcureX' }, { label: 'Requisitions' }]}
      />

      <div className="container-fluid px-3 px-md-4">
        {error && (
          <div className="alert-px alert-px-danger mb-3 d-flex flex-wrap align-items-center justify-content-between gap-2" role="alert">
            <span>{error}</span>
            <button type="button" className="btn-px btn-px-sm btn-px-secondary" onClick={loadData} disabled={loading}>
              Retry
            </button>
          </div>
        )}
        {/* Search & Filter Bar (FR-REQ-012) */}
        <div className="card surface-card border-0 mb-4 p-3" style={{ background: '#FBFAF7' }}>
          <form onSubmit={handleFilterSubmit} className="row g-2 align-items-center">
            <div className="col-12 col-md-3">
              <div className="input-group input-group-sm">
                <span className="input-group-text border-end-0 text-muted" style={{ background: '#FFFFFF', borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))' }}>
                  <Search size={14} />
                </span>
                <input
                  type="text"
                  className="form-control form-control-sm border-start-0"
                  placeholder="Search by reference #..."
                  aria-label="Search by reference number"
                  value={refNumber}
                  onChange={(e) => setRefNumber(e.target.value)}
                  style={{ borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))' }}
                />
              </div>
            </div>

            <div className="col-6 col-md-2">
              <select
                className="form-select form-select-sm"
                aria-label="Filter by Status"
                value={status}
                onChange={(e) => setStatus(e.target.value)}
                style={{ borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))', background: '#FFFFFF' }}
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
                aria-label="Filter by Department"
                value={departmentId}
                onChange={(e) => setDepartmentId(e.target.value)}
                style={{ borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))', background: '#FFFFFF' }}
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
                aria-label="Minimum Amount"
                value={minAmount}
                onChange={(e) => setMinAmount(e.target.value)}
                style={{ borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))' }}
              />
            </div>

            <div className="col-6 col-md-2">
              <input
                type="number"
                className="form-control form-control-sm"
                placeholder="Max Amount ($)"
                aria-label="Maximum Amount"
                value={maxAmount}
                onChange={(e) => setMaxAmount(e.target.value)}
                style={{ borderColor: 'var(--px-border-strong, rgba(51, 55, 49, 0.24))' }}
              />
            </div>

            <div className="col-12 col-md-1 d-flex gap-1">
              <button
                type="submit"
                className="btn btn-sm btn-px btn-px-primary flex-grow-1"
                aria-label="Apply filter"
                title="Apply filter"
                style={{ height: '31px', padding: '0 0.5rem' }}
              >
                <Filter size={14} aria-hidden="true" />
              </button>
              <button
                type="button"
                className="btn btn-sm btn-px btn-px-secondary"
                onClick={handleClearFilters}
                aria-label="Reset filter"
                title="Reset filter"
                style={{ height: '31px', padding: '0 0.5rem' }}
              >
                <RefreshCw size={14} aria-hidden="true" />
              </button>
            </div>
          </form>
        </div>

        {/* Enterprise Requisitions Table */}
        <div className="table-enterprise-container mb-4">
          <div className="table-scroll">
            <table className="table-enterprise">
              <thead>
                <tr>
                  <th scope="col" className="ps-4">Reference #</th>
                  <th scope="col">Title</th>
                  <th scope="col">Department</th>
                  <th scope="col">Required by</th>
                  <th scope="col" className="col-num">Total estimated</th>
                  <th scope="col">Version</th>
                  <th scope="col">Workflow status</th>
                  <th scope="col" className="col-num pe-4">Actions</th>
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
                      <td className="ps-4 font-monospace fw-semibold" style={{ color: 'var(--px-pine-primary, #195C4A)' }}>
                        <Link to={`/requisitions/${req.id}`} className="text-decoration-none" style={{ color: 'inherit' }}>
                          {req.requisitionNumber}
                        </Link>
                      </td>
                      <td className="fw-medium text-dark">{req.title}</td>
                      <td className="text-secondary">{req.departmentName || 'Engineering'}</td>
                      <td className="text-muted" style={{ fontSize: '0.8125rem' }}>{req.requiredByDate}</td>
                      <td className="col-num num-currency" style={{ color: 'var(--px-ink-primary, #20231F)' }}>
                        ${Number(req.totalAmount).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                      </td>
                      <td>
                        <span
                          className="badge"
                          style={{
                            background: 'rgba(51, 55, 49, 0.08)',
                            color: 'var(--px-text-secondary, #626861)',
                            border: '1px solid var(--px-border, rgba(51, 55, 49, 0.12))',
                            fontSize: '0.72rem',
                          }}
                        >
                          v{req.version}
                        </span>
                      </td>
                      <td>
                        <StatusBadge status={req.status} />
                      </td>
                      <td className="col-num pe-4">
                        <div className="d-inline-flex align-items-center gap-1">
                          <Link
                            to={`/requisitions/${req.id}`}
                            className="btn btn-sm btn-px btn-px-secondary"
                            title="View Details"
                            style={{ height: '30px', padding: '0 8px' }}
                          >
                            <Eye size={13} />
                          </Link>
                          {canCreateOrEdit && (req.status === 'DRAFT' || req.status === 'RETURNED_FOR_CORRECTION') && (
                            <Link
                              to={`/requisitions/${req.id}/edit`}
                              className="btn btn-sm btn-px btn-px-primary"
                              title="Edit Requisition"
                              style={{ height: '30px', padding: '0 8px' }}
                            >
                              <Edit2 size={13} />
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
          <div
            className="d-flex align-items-center justify-content-between py-2 px-4 border-top"
            style={{ background: 'rgba(234, 227, 215, 0.25)', borderColor: 'var(--px-border, rgba(51, 55, 49, 0.12))' }}
          >
            <span className="small text-secondary" style={{ fontSize: '0.8125rem' }}>
              Showing Page {page + 1} of {Math.ceil(totalElements / size) || 1} ({totalElements} requisitions)
            </span>
            <div className="d-inline-flex gap-1">
              <button
                className="btn btn-sm btn-px btn-px-secondary"
                disabled={page === 0}
                onClick={() => setPage((p) => p - 1)}
                style={{ height: '30px', fontSize: '0.8rem' }}
              >
                Previous
              </button>
              <button
                className="btn btn-sm btn-px btn-px-secondary"
                disabled={(page + 1) * size >= totalElements}
                onClick={() => setPage((p) => p + 1)}
                style={{ height: '30px', fontSize: '0.8rem' }}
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
