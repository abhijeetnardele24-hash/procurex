import React, { useEffect, useState } from 'react';
import { auditApi } from '../../api/auditApi';
import { AuditEvent } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ModalDialog } from '../../components/common/ModalDialog';
import { ControlStrip } from '../../components/layout/ControlStrip';
import { formatRoleLabel } from '../../utils/roles';
import {
  Download,
  Filter,
  RotateCcw,
  AlertCircle,
  FileCode,
  Shield,
  ChevronLeft,
  ChevronRight,
  Lock,
} from 'lucide-react';

export const AuditTrailView: React.FC = () => {
  const [events, setEvents] = useState<AuditEvent[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [currentPage, setCurrentPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Filters
  const [eventType, setEventType] = useState('');
  const [targetType, setTargetType] = useState('');
  const [targetId, setTargetId] = useState('');
  const [fromTime, setFromTime] = useState('');
  const [toTime, setToTime] = useState('');

  // Selected event payload modal
  const [selectedEvent, setSelectedEvent] = useState<AuditEvent | null>(null);

  const fetchEvents = async (page = 0) => {
    setLoading(true);
    setError(null);
    try {
      const res = await auditApi.searchEvents({
        eventType: eventType || undefined,
        targetType: targetType || undefined,
        targetId: targetId || undefined,
        fromTime: fromTime ? new Date(fromTime).toISOString() : undefined,
        toTime: toTime ? new Date(toTime).toISOString() : undefined,
        page,
        size: 15,
      });
      setEvents(res.content);
      setTotalElements(res.totalElements);
      setTotalPages(res.totalPages);
      setCurrentPage(page);
    } catch (err: any) {
      setError(err.message || 'Failed to search immutable audit trail');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchEvents(0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const handleFilterSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    fetchEvents(0);
  };

  const handleResetFilters = () => {
    setEventType('');
    setTargetType('');
    setTargetId('');
    setFromTime('');
    setToTime('');
    setTimeout(() => {
      fetchEvents(0);
    }, 0);
  };

  const handleExportCsv = () => {
    if (events.length === 0) return;
    const headers = ['Timestamp', 'EventType', 'ActorEmail', 'ActingRole', 'TargetType', 'TargetId', 'Action', 'Outcome', 'Summary'];
    const rows = events.map((ev) => [
      ev.serverTimestamp,
      ev.eventType,
      ev.actorEmail || 'SYSTEM',
      ev.actingRole || 'N/A',
      ev.targetType,
      ev.targetId,
      ev.action,
      ev.outcome,
      `"${(ev.summary || '').replace(/"/g, '""')}"`,
    ]);

    const csvContent = 'data:text/csv;charset=utf-8,' + [headers.join(','), ...rows.map((r) => r.join(','))].join('\n');
    const encodedUri = encodeURI(csvContent);
    const link = document.createElement('a');
    link.setAttribute('href', encodedUri);
    link.setAttribute('download', `procurex_audit_export_${new Date().toISOString().slice(0, 10)}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  };

  return (
    <div className="view-container">
      <ControlStrip
        breadcrumbs={['ProcureX', 'Compliance', 'Audit Trail']}
        title="Immutable Forensic Audit Trail"
        actions={
          <button
            className="btn-px btn-px-secondary"
            onClick={handleExportCsv}
            disabled={events.length === 0}
            id="btn-export-audit-csv"
          >
            <Download size={16} /> Export filtered CSV
          </button>
        }
      />

      {error && (
        <div className="alert-px alert-px-danger mb-4 d-flex flex-wrap align-items-center justify-content-between gap-2" role="alert">
          <div className="d-flex align-items-center">
            <AlertCircle size={18} className="me-2 text-danger flex-shrink-0" aria-hidden="true" />
            <span>{error}</span>
          </div>
          <button type="button" className="btn-px btn-px-sm btn-px-secondary" onClick={() => fetchEvents(currentPage)}>
            Retry
          </button>
        </div>
      )}

      {/* Filter Toolbar */}
      <form onSubmit={handleFilterSubmit} className="surface-card p-3 mb-4">
        <div className="row g-3 mb-3">
          <div className="col-md-2 col-sm-6">
            <label className="form-label-px" htmlFor="audit-event-type">Event type</label>
            <input
              id="audit-event-type"
              type="text"
              placeholder="e.g., REQ_SUBMITTED"
              value={eventType}
              onChange={(e) => setEventType(e.target.value)}
              className="form-control-px"
            />
          </div>
          <div className="col-md-2 col-sm-6">
            <label className="form-label-px" htmlFor="audit-target-type">Target entity</label>
            <select
              id="audit-target-type"
              value={targetType}
              onChange={(e) => setTargetType(e.target.value)}
              className="form-control-px"
            >
              <option value="">All entities</option>
              <option value="REQUISITION">Requisition</option>
              <option value="VENDOR">Vendor</option>
              <option value="APPROVAL_TASK">Approval task</option>
              <option value="USER">User / auth</option>
              <option value="DOCUMENT">Document</option>
            </select>
          </div>
          <div className="col-md-3 col-sm-6">
            <label className="form-label-px" htmlFor="audit-target-id">Target identifier</label>
            <input
              id="audit-target-id"
              type="text"
              placeholder="UUID or code"
              value={targetId}
              onChange={(e) => setTargetId(e.target.value)}
              className="form-control-px font-monospace"
            />
          </div>
          <div className="col-md-2 col-sm-6">
            <label className="form-label-px" htmlFor="audit-from-time">From date/time</label>
            <input
              id="audit-from-time"
              type="datetime-local"
              value={fromTime}
              onChange={(e) => setFromTime(e.target.value)}
              className="form-control-px"
            />
          </div>
          <div className="col-md-3 col-sm-6">
            <label className="form-label-px" htmlFor="audit-to-time">To date/time</label>
            <input
              id="audit-to-time"
              type="datetime-local"
              value={toTime}
              onChange={(e) => setToTime(e.target.value)}
              className="form-control-px"
            />
          </div>
        </div>

        <div className="d-flex justify-content-end gap-2">
          <button
            type="button"
            className="btn-px btn-px-ghost"
            onClick={handleResetFilters}
          >
            <RotateCcw size={14} className="me-1" /> Reset filters
          </button>
          <button
            type="submit"
            className="btn-px btn-px-primary"
          >
            <Filter size={14} className="me-1" /> Apply filter query
          </button>
        </div>
      </form>

      {/* Audit Log Table */}
      {loading ? (
        <div className="surface-card p-5 text-center text-muted">
          Retrieving audit records from immutable ledger...
        </div>
      ) : events.length === 0 ? (
        <div className="surface-card p-5 text-center">
          <Shield size={32} className="text-muted mb-2" />
          <h4 className="fw-semibold text-dark">No audit records found</h4>
          <p className="text-muted small mb-0">No audit events matched the specified filter criteria.</p>
        </div>
      ) : (
        <div className="table-enterprise-container">
          <div className="table-scroll">
            <table className="table-enterprise">
              <thead>
                <tr>
                  <th style={{ width: '170px' }}>Server timestamp</th>
                  <th style={{ width: '160px' }}>Event type</th>
                  <th>Principal actor</th>
                  <th>Target entity</th>
                  <th>Action summary</th>
                  <th style={{ width: '120px' }}>Outcome</th>
                  <th style={{ width: '120px', textAlign: 'right' }}>Payload</th>
                </tr>
              </thead>
              <tbody>
                {events.map((ev) => (
                  <tr key={ev.id}>
                    <td>
                      <span className="font-monospace small text-muted">
                        {new Date(ev.serverTimestamp).toLocaleString()}
                      </span>
                    </td>
                    <td>
                      <span className="font-monospace small px-2 py-0.5 rounded bg-surface-subtle border">
                        {ev.eventType}
                      </span>
                    </td>
                    <td>
                      <div className="fw-medium text-dark">{ev.actorEmail || 'SYSTEM'}</div>
                      {ev.actingRole && (
                        <div className="small text-muted">{formatRoleLabel(ev.actingRole)}</div>
                      )}
                    </td>
                    <td>
                      <span className="fw-medium">{ev.targetType}:</span>{' '}
                      <span className="font-monospace small text-muted">
                        {ev.targetId.slice(0, 8)}...
                      </span>
                    </td>
                    <td>
                      <div className="text-dark">{ev.action}</div>
                      {ev.summary && (
                        <div className="small text-muted">{ev.summary}</div>
                      )}
                    </td>
                    <td>
                      <StatusBadge status={ev.outcome} />
                    </td>
                    <td style={{ textAlign: 'right' }}>
                      {ev.changePayload ? (
                        <button
                          className="btn-px btn-px-sm btn-px-secondary"
                          onClick={() => setSelectedEvent(ev)}
                        >
                          <FileCode size={13} className="me-1" /> Inspect
                        </button>
                      ) : (
                        <span className="text-muted small">—</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/* Pagination Footer */}
          <div className="d-flex justify-content-between align-items-center p-3 border-top bg-surface-subtle">
            <div className="small text-muted">
              Showing {events.length} of {totalElements} records (Page {currentPage + 1} of {totalPages || 1})
            </div>
            <div className="d-flex gap-2">
              <button
                className="btn-px btn-px-sm btn-px-secondary"
                disabled={currentPage === 0}
                onClick={() => fetchEvents(currentPage - 1)}
              >
                <ChevronLeft size={14} className="me-1" /> Previous
              </button>
              <button
                className="btn-px btn-px-sm btn-px-secondary"
                disabled={currentPage >= totalPages - 1}
                onClick={() => fetchEvents(currentPage + 1)}
              >
                Next <ChevronRight size={14} className="ms-1" />
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Change Payload Inspection */}
      <ModalDialog
        isOpen={Boolean(selectedEvent)}
        title="Audit event payload"
        subtitle={selectedEvent ? `ID: ${selectedEvent.id} • ${selectedEvent.eventType}` : undefined}
        onClose={() => setSelectedEvent(null)}
        maxWidth="640px"
        footer={
          <div className="w-100 d-flex flex-wrap justify-content-between align-items-center gap-2">
            <div className="small text-muted d-flex align-items-center gap-1">
              <Lock size={13} aria-hidden="true" /> Redacted sensitive fields (FR-AUD-003)
            </div>
            <button
              type="button"
              className="btn-px btn-px-primary"
              onClick={() => setSelectedEvent(null)}
            >
              Close
            </button>
          </div>
        }
      >
        {selectedEvent && (
          <div
            className="p-3 rounded bg-surface-subtle font-monospace small border"
            style={{ overflowY: 'auto', whiteSpace: 'pre-wrap', maxHeight: '400px' }}
          >
            {(() => {
              try {
                const parsed = JSON.parse(selectedEvent.changePayload || '{}');
                return JSON.stringify(parsed, null, 2);
              } catch {
                return selectedEvent.changePayload;
              }
            })()}
          </div>
        )}
      </ModalDialog>
    </div>
  );
};
