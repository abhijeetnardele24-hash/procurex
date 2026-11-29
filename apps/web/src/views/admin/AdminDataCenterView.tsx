import React, { useCallback, useEffect, useState } from 'react';
import { Database, Download, RefreshCw, Search } from 'lucide-react';
import { adminDataApi, AdminDataPageResponse, AdminEntitySummary } from '../../api/adminDataApi';
import { StatusBadge } from '../../components/common/StatusBadge';

function sanitizeCsvCell(value: string): string {
  const safe = value ?? '';
  const neutralized = /^[=+\-@\t\r]/.test(safe) ? `'${safe}` : safe;
  return `"${neutralized.replace(/"/g, '""')}"`;
}

export const AdminDataCenterView: React.FC = () => {
  const [summaries, setSummaries] = useState<AdminEntitySummary[]>([]);
  const [selectedEntity, setSelectedEntity] = useState('USERS');
  const [searchTerm, setSearchTerm] = useState('');
  const [appliedQuery, setAppliedQuery] = useState('');
  const [page, setPage] = useState(0);
  const [pageData, setPageData] = useState<AdminDataPageResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [summaryRes, recordsRes] = await Promise.all([
        adminDataApi.getSummary(),
        adminDataApi.getRecords(selectedEntity, appliedQuery, page, 20),
      ]);
      setSummaries(summaryRes.entities);
      setPageData(recordsRes);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load tenant data center.');
    } finally {
      setLoading(false);
    }
  }, [selectedEntity, appliedQuery, page]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    setPage(0);
    setAppliedQuery(searchTerm);
  };

  const handleExportCsv = () => {
    if (!pageData || pageData.content.length === 0) return;
    const headers = ['ID', 'Code', 'Title', 'Details', 'Status', 'Created At'];
    const lines = [
      headers.map(sanitizeCsvCell).join(','),
      ...pageData.content.map((row) =>
        [row.id, row.code, row.title, row.subtitle, row.status, row.createdAt]
          .map((cell) => sanitizeCsvCell(String(cell ?? '')))
          .join(',')
      ),
    ];
    const blob = new Blob([lines.join('\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `procurex-${selectedEntity.toLowerCase()}-page-${page + 1}.csv`;
    link.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="container-fluid py-3 px-2 px-md-4">
      <div className="d-flex flex-wrap align-items-center justify-content-between gap-2 mb-4">
        <div>
          <div className="d-flex align-items-center gap-2">
            <Database size={20} style={{ color: 'var(--px-pine-primary)' }} />
            <h1 className="h4 fw-bold mb-0">Administrator Data Center</h1>
          </div>
          <p className="text-muted small mb-0 mt-1">
            Read-only, tenant-scoped inspection across ProcureX operational records with sensitive credentials redacted.
          </p>
        </div>

        <div className="d-flex gap-2">
          <button
            type="button"
            className="btn btn-sm btn-outline-secondary d-inline-flex align-items-center gap-1"
            onClick={loadData}
            disabled={loading}
          >
            <RefreshCw size={14} />
            <span>Refresh</span>
          </button>
          <button
            type="button"
            className="btn btn-sm btn-outline-primary d-inline-flex align-items-center gap-1"
            onClick={handleExportCsv}
            disabled={!pageData || pageData.content.length === 0}
          >
            <Download size={14} />
            <span>Export CSV</span>
          </button>
        </div>
      </div>

      {/* Entity Summary Cards */}
      <div className="row g-2 mb-4">
        {summaries.map((item) => {
          const active = item.entity === selectedEntity;
          return (
            <div key={item.entity} className="col-6 col-sm-4 col-lg">
              <button
                type="button"
                className={`card w-100 text-start border shadow-sm p-3 ${active ? 'border-primary bg-light' : ''}`}
                onClick={() => {
                  setSelectedEntity(item.entity);
                  setPage(0);
                }}
                aria-pressed={active}
              >
                <div className="small text-muted fw-semibold text-truncate">{item.label}</div>
                <div className="h5 fw-bold mb-0 mt-1">{item.totalCount}</div>
              </button>
            </div>
          );
        })}
      </div>

      {/* Search & Filter Toolbar */}
      <div className="card border shadow-sm">
        <div className="card-header bg-white py-3 d-flex flex-wrap align-items-center justify-content-between gap-2">
          <form onSubmit={handleSearch} className="d-flex gap-2 flex-grow-1" style={{ maxWidth: '420px' }}>
            <label htmlFor="admin-data-search" className="visually-hidden">
              Search records
            </label>
            <div className="input-group input-group-sm">
              <span className="input-group-text bg-white">
                <Search size={14} />
              </span>
              <input
                id="admin-data-search"
                type="search"
                className="form-control"
                placeholder={`Search ${selectedEntity.toLowerCase().replace('_', ' ')}...`}
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
              />
            </div>
            <button type="submit" className="btn btn-sm btn-primary">
              Search
            </button>
          </form>

          {pageData && (
            <div className="small text-muted">
              Showing {pageData.content.length} of {pageData.totalElements} records
            </div>
          )}
        </div>

        <div className="card-body p-0">
          {error && (
            <div className="alert alert-danger m-3 d-flex align-items-center justify-content-between" role="alert">
              <span>{error}</span>
              <button type="button" className="btn btn-sm btn-outline-danger" onClick={loadData}>
                Retry
              </button>
            </div>
          )}

          {loading ? (
            <div className="p-4 text-center text-muted small">Loading tenant records...</div>
          ) : !pageData || pageData.content.length === 0 ? (
            <div className="p-4 text-center text-muted small">No records match the current filter.</div>
          ) : (
            <div className="table-responsive">
              <table className="table table-hover align-middle mb-0">
                <thead>
                  <tr>
                    <th>Identifier</th>
                    <th>Title / Name</th>
                    <th>Details</th>
                    <th>Status</th>
                    <th>Created</th>
                  </tr>
                </thead>
                <tbody>
                  {pageData.content.map((row) => (
                    <tr key={row.id}>
                      <td className="small fw-semibold text-nowrap">{row.code}</td>
                      <td className="small">{row.title}</td>
                      <td className="small text-muted">{row.subtitle}</td>
                      <td>
                        <StatusBadge status={row.status} />
                      </td>
                      <td className="small text-muted text-nowrap">
                        {row.createdAt ? new Date(row.createdAt).toLocaleString() : '—'}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        {pageData && pageData.totalPages > 1 && (
          <div className="card-footer bg-white d-flex justify-content-between align-items-center py-2">
            <button
              type="button"
              className="btn btn-sm btn-outline-secondary"
              disabled={page <= 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
            >
              Previous
            </button>
            <span className="small text-muted">
              Page {page + 1} of {pageData.totalPages}
            </span>
            <button
              type="button"
              className="btn btn-sm btn-outline-secondary"
              disabled={page + 1 >= pageData.totalPages}
              onClick={() => setPage((p) => p + 1)}
            >
              Next
            </button>
          </div>
        )}
      </div>
    </div>
  );
};
