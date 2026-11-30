import React, { useState, useEffect, useCallback } from 'react';
import {
  reportingApi,
  DashboardMetrics,
  ProcurementSummaryRow,
  ExportTokenResponse,
} from '../../api/reportingApi';
import { StatusBadge } from '../../components/common/StatusBadge';
import {
  TrendingUp,
  Download,
  Filter,
  DollarSign,
  Clock,
  ShieldCheck,
  Package,
  Layers,
  FileSpreadsheet,
  AlertCircle,
} from 'lucide-react';

export const AnalyticsDashboardView: React.FC = () => {
  const [metrics, setMetrics] = useState<DashboardMetrics | null>(null);
  const [records, setRecords] = useState<ProcurementSummaryRow[]>([]);
  const [statusFilter, setStatusFilter] = useState<string>('');
  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [exportSuccess, setExportSuccess] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const [m, r] = await Promise.all([
        reportingApi.getDashboardMetrics(),
        reportingApi.getProcurementSummary(statusFilter || undefined),
      ]);
      setMetrics(m);
      setRecords(r);
    } catch (err: any) {
      setError(err?.message || 'Failed to load procurement analytics');
    } finally {
      setLoading(false);
    }
  }, [statusFilter]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleExportCsv = async () => {
    try {
      setExporting(true);
      setError(null);
      const res: ExportTokenResponse = await reportingApi.exportCsv({
        reportType: 'PROCUREMENT_SUMMARY',
        status: statusFilter || undefined,
      });

      // Trigger safe browser download
      window.open(res.downloadUrl, '_blank');
      setExportSuccess(`Report exported successfully! Downloaded ${res.rowCount} records with spreadsheet formula protection.`);
    } catch (err: any) {
      setError(err?.message || 'Failed to export CSV report');
    } finally {
      setExporting(false);
    }
  };

  if (loading && !metrics) {
    return (
      <div className="p-4 text-center">
        <div className="spinner-border text-primary" role="status" />
        <p className="mt-2 text-muted">Aggregating procurement metrics & intelligence...</p>
      </div>
    );
  }

  const counters = metrics?.summaryCounters || {};

  return (
    <div className="container-fluid py-4">
      {/* Header */}
      <div className="d-flex flex-wrap align-items-start align-items-md-center justify-content-between gap-3 mb-4">
        <div className="flex-grow-1" style={{ minWidth: '240px' }}>
          <h2 className="mb-0 fw-bold d-flex align-items-center gap-2">
            <TrendingUp size={24} className="text-primary flex-shrink-0" /> Procurement Analytics & Intelligence
          </h2>
          <p className="text-muted small mb-0 mt-1">
            Real-time role-scoped KPI dashboards, privacy-protected supplier aggregations, and CSV exports
          </p>
        </div>

        <button
          type="button"
          className="btn btn-outline-success d-inline-flex align-items-center gap-2 flex-shrink-0"
          onClick={handleExportCsv}
          disabled={exporting}
        >
          <Download size={16} />
          {exporting ? 'Generating Export...' : 'Export CSV Report'}
        </button>
      </div>

      {error && (
        <div className="alert alert-danger alert-dismissible fade show" role="alert">
          <AlertCircle size={18} className="me-2" />
          {error}
          <button type="button" className="btn-close" onClick={() => setError(null)} />
        </div>
      )}

      {exportSuccess && (
        <div className="alert alert-success alert-dismissible fade show" role="alert">
          <FileSpreadsheet size={18} className="me-2" />
          {exportSuccess}
          <button type="button" className="btn-close" onClick={() => setExportSuccess(null)} />
        </div>
      )}

      {/* KPI Overview Cards */}
      <div className="row g-4 mb-4">
        {metrics?.role === 'ADMINISTRATOR' && (
          <>
            <div className="col-md-3">
              <div className="card shadow-sm border-0 p-3">
                <span className="text-muted small">Total Committed Spend</span>
                <div className="fs-4 fw-bold text-success mt-1 d-flex align-items-center gap-1">
                  <DollarSign size={20} />
                  {Number(counters.totalSpend || 0).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
                </div>
                <span className="text-muted small mt-1">{counters.orderCount || 0} Purchase Orders</span>
              </div>
            </div>
            <div className="col-md-3">
              <div className="card shadow-sm border-0 p-3">
                <span className="text-muted small">Pending Approvals</span>
                <div className="fs-4 fw-bold text-warning mt-1 d-flex align-items-center gap-1">
                  <Clock size={20} />
                  {counters.pendingApprovals || 0}
                </div>
                <span className="text-muted small mt-1">Awaiting workflow sign-off</span>
              </div>
            </div>
            <div className="col-md-3">
              <div className="card shadow-sm border-0 p-3">
                <span className="text-muted small">Active Supplier Orders</span>
                <div className="fs-4 fw-bold text-primary mt-1 d-flex align-items-center gap-1">
                  <Package size={20} />
                  {counters.issuedOrders || 0}
                </div>
                <span className="text-muted small mt-1">{counters.completedOrders || 0} Fully Received</span>
              </div>
            </div>
            <div className="col-md-3">
              <div className="surface-card p-3">
                <span className="text-muted small">Policy Compliance Rate</span>
                <div className="fs-4 fw-bold text-dark mt-1 d-flex align-items-center gap-1 tabular-nums">
                  <ShieldCheck size={20} className="text-success" />
                  {counters.complianceRate !== undefined && counters.complianceRate !== null
                    ? `${counters.complianceRate}%`
                    : '—'}
                </div>
                <span className="text-muted small mt-1">Zero unauthorized spend</span>
              </div>
            </div>
          </>
        )}

        {metrics?.role === 'REQUESTER' && (
          <>
            <div className="col-md-3">
              <div className="surface-card p-3">
                <span className="text-muted small">My Requisitions</span>
                <div className="fs-4 fw-bold text-primary mt-1 tabular-nums">{counters.myRequisitionsTotal || 0}</div>
                <span className="text-muted small mt-1">Total created requests</span>
              </div>
            </div>
            <div className="col-md-3">
              <div className="surface-card p-3">
                <span className="text-muted small">Pending Review</span>
                <div className="fs-4 fw-bold text-warning mt-1 tabular-nums">{counters.pendingApprovals || 0}</div>
                <span className="text-muted small mt-1">Awaiting approval</span>
              </div>
            </div>
            <div className="col-md-3">
              <div className="surface-card p-3">
                <span className="text-muted small">Approved Requests</span>
                <div className="fs-4 fw-bold text-success mt-1 tabular-nums">{counters.approvedCount || 0}</div>
                <span className="text-muted small mt-1">Ready for purchasing</span>
              </div>
            </div>
            <div className="col-md-3">
              <div className="surface-card p-3">
                <span className="text-muted small">Approved Spend</span>
                <div className="fs-4 fw-bold text-dark mt-1 num-currency">
                  ${Number(counters.approvedSpend || 0).toFixed(2)}
                </div>
                <span className="text-muted small mt-1">Fiscal year-to-date</span>
              </div>
            </div>
          </>
        )}

        {metrics?.role === 'APPROVER' && (
          <>
            <div className="col-md-4">
              <div className="surface-card p-3">
                <span className="text-muted small">Pending Approval Queue</span>
                <div className="fs-4 fw-bold text-warning mt-1 tabular-nums">{counters.pendingReviewsCount || 0}</div>
                <span className="text-muted small mt-1">Awaiting your authorization</span>
              </div>
            </div>
            <div className="col-md-4">
              <div className="surface-card p-3">
                <span className="text-muted small">Average Queue Aging</span>
                <div className="fs-4 fw-bold text-primary mt-1 tabular-nums">
                  {counters.averageQueueAgingDays !== undefined && counters.averageQueueAgingDays !== null
                    ? `${counters.averageQueueAgingDays} Days`
                    : '—'}
                </div>
                <span className="text-muted small mt-1">Within target SLA</span>
              </div>
            </div>
            <div className="col-md-4">
              <div className="card shadow-sm border-0 p-3">
                <span className="text-muted small">Decided Decisions</span>
                <div className="fs-4 fw-bold text-success mt-1">{counters.decidedThisMonth || 0}</div>
                <span className="text-muted small mt-1">This month</span>
              </div>
            </div>
          </>
        )}

        {metrics?.role === 'VENDOR_USER' && (
          <>
            <div className="col-md-4">
              <div className="card shadow-sm border-0 p-3">
                <span className="text-muted small">Total Awarded Orders</span>
                <div className="fs-4 fw-bold text-primary mt-1">{counters.totalOrdersCount || 0}</div>
                <span className="text-muted small mt-1">Orders with your organization</span>
              </div>
            </div>
            <div className="col-md-4">
              <div className="card shadow-sm border-0 p-3">
                <span className="text-muted small">Active Open Orders</span>
                <div className="fs-4 fw-bold text-warning mt-1">{counters.openOrdersCount || 0}</div>
                <span className="text-muted small mt-1">Pending delivery fulfillment</span>
              </div>
            </div>
            <div className="col-md-4">
              <div className="card shadow-sm border-0 p-3">
                <span className="text-muted small">Total Order Value</span>
                <div className="fs-4 fw-bold text-success mt-1">
                  ${Number(counters.totalOrderValue || 0).toFixed(2)}
                </div>
                <span className="text-muted small mt-1">Contracted commercial volume</span>
              </div>
            </div>
          </>
        )}
      </div>

      {/* Main Section */}
      <div className="row g-4">
        {/* Left: Summary Table */}
        <div className="col-lg-8">
          <div className="card shadow-sm border-0 mb-4">
            <div className="card-header bg-white py-3 border-bottom d-flex align-items-center justify-content-between">
              <div className="d-flex align-items-center gap-2">
                <Layers size={18} className="text-primary" />
                <h5 className="card-title mb-0 fw-semibold">Filtered Procurement Records</h5>
              </div>

              {/* Status Filter */}
              <div className="d-flex align-items-center gap-2">
                <Filter size={15} className="text-muted" />
                <select
                  aria-label="Filter procurement records by status"
                  className="form-select form-select-sm"
                  style={{ width: 'min(180px, 100%)' }}
                  value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value)}
                >
                  <option value="">All Statuses</option>
                  <option value="DRAFT">Draft</option>
                  <option value="PENDING_APPROVAL">Pending Approval</option>
                  <option value="APPROVED">Approved</option>
                  <option value="ISSUED">Issued</option>
                  <option value="ACKNOWLEDGED">Acknowledged</option>
                  <option value="PARTIALLY_RECEIVED">Partially Received</option>
                  <option value="COMPLETED">Completed</option>
                  <option value="CANCELLED">Cancelled</option>
                </select>
              </div>
            </div>

            <div className="table-responsive">
              <table className="table table-hover align-middle mb-0">
                <thead className="table-light small text-uppercase">
                  <tr>
                    <th>Reference #</th>
                    <th>Partner / Vendor</th>
                    <th>Department</th>
                    <th>Category</th>
                    <th className="text-end">Amount</th>
                    <th>Status</th>
                    <th>Date</th>
                  </tr>
                </thead>
                <tbody>
                  {records.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="text-center py-4 text-muted small">
                        No procurement records found matching the active criteria.
                      </td>
                    </tr>
                  ) : (
                    records.map((r) => (
                      <tr key={r.id}>
                        <td className="fw-bold text-primary">{r.referenceNumber}</td>
                        <td className="small">{r.vendorName}</td>
                        <td className="small text-muted">{r.departmentName}</td>
                        <td className="small">
                          <span className="badge bg-light text-dark">{r.categoryName}</span>
                        </td>
                        <td className="text-end fw-bold">
                          ${Number(r.amount).toFixed(2)} {r.currency}
                        </td>
                        <td>
                          <StatusBadge status={r.status} />
                        </td>
                        <td className="small text-muted">
                          {new Date(r.createdAt).toLocaleDateString()}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>

        {/* Right: Category Distribution & Activity Feed */}
        <div className="col-lg-4">
          {/* Side-Channel Protected Grouping Breakdown (FR-RPT-007) */}
          {metrics?.categoryBreakdown && metrics.categoryBreakdown.length > 0 && (
            <div className="card shadow-sm border-0 mb-4">
              <div className="card-header bg-white py-3 border-bottom">
                <h5 className="card-title mb-0 fw-semibold" style={{ fontSize: '0.95rem' }}>
                  Spend by Supplier Breakdown
                </h5>
                <span className="text-muted small" style={{ fontSize: '0.75rem' }}>
                  Suppliers with &lt; 3 orders are grouped for privacy protection
                </span>
              </div>
              <div className="card-body p-0">
                <ul className="list-group list-group-flush">
                  {metrics.categoryBreakdown.map((cat, idx) => (
                    <li key={idx} className="list-group-item d-flex justify-content-between align-items-center py-2">
                      <div>
                        <div className="fw-semibold small">{cat.categoryName}</div>
                        <span className="text-muted small" style={{ fontSize: '0.72rem' }}>
                          {cat.orderCount} orders
                        </span>
                      </div>
                      <span className="fw-bold text-dark small">
                        ${Number(cat.totalAmount).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            </div>
          )}

          {/* Recent Audit Activities */}
          <div className="card shadow-sm border-0">
            <div className="card-header bg-white py-3 border-bottom">
              <h5 className="card-title mb-0 fw-semibold" style={{ fontSize: '0.95rem' }}>
                Recent Operational Activity
              </h5>
            </div>
            <div className="card-body p-0">
              {metrics?.recentActivities.length === 0 ? (
                <div className="p-3 text-center text-muted small">No recent activities logged.</div>
              ) : (
                <ul className="list-group list-group-flush">
                  {metrics?.recentActivities.map((act, idx) => (
                    <li key={idx} className="list-group-item p-3">
                      <div className="d-flex justify-content-between align-items-center mb-1">
                        <span className="badge bg-secondary-subtle text-dark" style={{ fontSize: '0.7rem' }}>
                          {act.type}
                        </span>
                        <StatusBadge status={act.status} />
                      </div>
                      <div className="small text-dark mb-1">{act.description}</div>
                      <div className="text-muted small" style={{ fontSize: '0.72rem' }}>
                        {new Date(act.timestamp).toLocaleString()}
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
