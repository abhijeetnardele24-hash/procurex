import React, { useEffect, useState } from 'react';
import { auditApi } from '../../api/auditApi';
import { AuditEvent } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';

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
      <div className="view-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.5rem' }}>
        <div>
          <h1 style={{ margin: 0, fontSize: '1.5rem', fontWeight: 600 }}>Immutable Forensic Audit Trail</h1>
          <p style={{ margin: '0.25rem 0 0', color: 'var(--color-text-secondary)', fontSize: '0.875rem' }}>
            Cryptographically sealed, append-only chronological record of all state transitions and governance decisions (FR-AUD-001..005).
          </p>
        </div>
        <div>
          <button
            className="btn btn-outline"
            onClick={handleExportCsv}
            disabled={events.length === 0}
            id="btn-export-audit-csv"
          >
            📥 Export Filtered CSV
          </button>
        </div>
      </div>

      {error && (
        <div className="alert alert-danger" style={{ marginBottom: '1rem', padding: '0.75rem 1rem', background: '#fee2e2', color: '#991b1b', borderRadius: '4px' }}>
          {error}
        </div>
      )}

      {/* Filter Toolbar */}
      <form onSubmit={handleFilterSubmit} className="card" style={{ background: 'var(--color-surface)', padding: '1rem', borderRadius: '6px', border: '1px solid var(--color-border)', marginBottom: '1rem' }}>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: '0.75rem', marginBottom: '0.75rem' }}>
          <div>
            <label style={{ display: 'block', fontSize: '0.75rem', fontWeight: 500, color: 'var(--color-text-secondary)', marginBottom: '0.2rem' }}>Event Type</label>
            <input
              type="text"
              placeholder="e.g., REQ_SUBMITTED"
              value={eventType}
              onChange={(e) => setEventType(e.target.value)}
              style={{ width: '100%', padding: '0.4rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontSize: '0.85rem' }}
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '0.75rem', fontWeight: 500, color: 'var(--color-text-secondary)', marginBottom: '0.2rem' }}>Target Entity Type</label>
            <select
              value={targetType}
              onChange={(e) => setTargetType(e.target.value)}
              style={{ width: '100%', padding: '0.4rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontSize: '0.85rem' }}
            >
              <option value="">All Entities</option>
              <option value="REQUISITION">Requisition</option>
              <option value="VENDOR">Vendor</option>
              <option value="APPROVAL_TASK">Approval Task</option>
              <option value="USER">User / Auth</option>
              <option value="DOCUMENT">Document</option>
            </select>
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '0.75rem', fontWeight: 500, color: 'var(--color-text-secondary)', marginBottom: '0.2rem' }}>Target Identifier</label>
            <input
              type="text"
              placeholder="UUID or Code"
              value={targetId}
              onChange={(e) => setTargetId(e.target.value)}
              style={{ width: '100%', padding: '0.4rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontSize: '0.85rem', fontFamily: 'monospace' }}
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '0.75rem', fontWeight: 500, color: 'var(--color-text-secondary)', marginBottom: '0.2rem' }}>From Date/Time</label>
            <input
              type="datetime-local"
              value={fromTime}
              onChange={(e) => setFromTime(e.target.value)}
              style={{ width: '100%', padding: '0.4rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontSize: '0.85rem' }}
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '0.75rem', fontWeight: 500, color: 'var(--color-text-secondary)', marginBottom: '0.2rem' }}>To Date/Time</label>
            <input
              type="datetime-local"
              value={toTime}
              onChange={(e) => setToTime(e.target.value)}
              style={{ width: '100%', padding: '0.4rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontSize: '0.85rem' }}
            />
          </div>
        </div>

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.5rem' }}>
          <button type="button" className="btn btn-outline" onClick={handleResetFilters} style={{ fontSize: '0.8rem', padding: '0.3rem 0.75rem' }}>
            Reset Filters
          </button>
          <button type="submit" className="btn btn-primary" style={{ fontSize: '0.8rem', padding: '0.3rem 0.75rem' }}>
            Apply Filter Query
          </button>
        </div>
      </form>

      {/* Audit Log Table */}
      {loading ? (
        <div style={{ textAlign: 'center', padding: '3rem', color: 'var(--color-text-secondary)' }}>
          Retrieving audit records from immutable ledger...
        </div>
      ) : events.length === 0 ? (
        <div className="card" style={{ padding: '3rem', textAlign: 'center', background: 'var(--color-surface)' }}>
          <h3>No Audit Records Found</h3>
          <p style={{ color: 'var(--color-text-secondary)', margin: '0.5rem auto' }}>
            No audit events matched the specified filter criteria.
          </p>
        </div>
      ) : (
        <div className="card" style={{ background: 'var(--color-surface)', borderRadius: '6px', border: '1px solid var(--color-border)', overflowX: 'auto' }}>
          <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '0.85rem' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Server Timestamp</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Event Type</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Principal Actor</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Target Entity</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Action Summary</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Outcome</th>
                <th style={{ padding: '0.6rem 0.75rem', fontSize: '0.75rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)', textAlign: 'right' }}>Payload</th>
              </tr>
            </thead>
            <tbody>
              {events.map((ev) => (
                <tr key={ev.id} style={{ borderBottom: '1px solid var(--color-border)' }}>
                  <td style={{ padding: '0.6rem 0.75rem', fontFamily: 'monospace', whiteSpace: 'nowrap' }}>
                    {new Date(ev.serverTimestamp).toLocaleString()}
                  </td>
                  <td style={{ padding: '0.6rem 0.75rem' }}>
                    <code style={{ fontSize: '0.8rem', background: 'var(--color-bg-secondary)', padding: '0.15rem 0.3rem', borderRadius: '3px' }}>
                      {ev.eventType}
                    </code>
                  </td>
                  <td style={{ padding: '0.6rem 0.75rem' }}>
                    <div style={{ fontWeight: 500 }}>{ev.actorEmail || 'SYSTEM'}</div>
                    {ev.actingRole && (
                      <div style={{ fontSize: '0.7rem', color: 'var(--color-text-secondary)' }}>{ev.actingRole}</div>
                    )}
                  </td>
                  <td style={{ padding: '0.6rem 0.75rem' }}>
                    <span style={{ fontWeight: 500 }}>{ev.targetType}:</span>{' '}
                    <code style={{ fontSize: '0.75rem' }}>{ev.targetId.slice(0, 8)}...</code>
                  </td>
                  <td style={{ padding: '0.6rem 0.75rem' }}>
                    <div>{ev.action}</div>
                    {ev.summary && (
                      <div style={{ fontSize: '0.75rem', color: 'var(--color-text-secondary)' }}>{ev.summary}</div>
                    )}
                  </td>
                  <td style={{ padding: '0.6rem 0.75rem' }}>
                    <StatusBadge status={ev.outcome} />
                  </td>
                  <td style={{ padding: '0.6rem 0.75rem', textAlign: 'right' }}>
                    {ev.changePayload ? (
                      <button
                        className="btn btn-sm btn-outline"
                        onClick={() => setSelectedEvent(ev)}
                        style={{ fontSize: '0.75rem', padding: '0.2rem 0.4rem' }}
                      >
                        Inspect Payload
                      </button>
                    ) : (
                      <span style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem' }}>—</span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>

          {/* Pagination Footer */}
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '0.75rem 1rem', borderTop: '1px solid var(--color-border)' }}>
            <div style={{ fontSize: '0.8rem', color: 'var(--color-text-secondary)' }}>
              Showing {events.length} of {totalElements} immutable records (Page {currentPage + 1} of {totalPages || 1})
            </div>
            <div style={{ display: 'flex', gap: '0.5rem' }}>
              <button
                className="btn btn-sm btn-outline"
                disabled={currentPage === 0}
                onClick={() => fetchEvents(currentPage - 1)}
              >
                Previous
              </button>
              <button
                className="btn btn-sm btn-outline"
                disabled={currentPage >= totalPages - 1}
                onClick={() => fetchEvents(currentPage + 1)}
              >
                Next
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Change Payload Inspection */}
      {selectedEvent && (
        <div className="modal-backdrop" style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1000 }}>
          <div className="modal-card" style={{ background: 'var(--color-surface)', borderRadius: '8px', padding: '1.5rem', width: '100%', maxWidth: '640px', maxHeight: '80vh', display: 'flex', flexDirection: 'column' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1rem', borderBottom: '1px solid var(--color-border)', paddingBottom: '0.5rem' }}>
              <div>
                <h2 style={{ margin: 0, fontSize: '1.15rem' }}>Audit Event Payload</h2>
                <div style={{ fontSize: '0.8rem', color: 'var(--color-text-secondary)' }}>
                  ID: {selectedEvent.id} • {selectedEvent.eventType}
                </div>
              </div>
              <button className="btn btn-outline" onClick={() => setSelectedEvent(null)} style={{ padding: '0.2rem 0.5rem' }}>
                ✕
              </button>
            </div>

            <div style={{ flex: 1, overflowY: 'auto', background: 'var(--color-bg-secondary)', padding: '1rem', borderRadius: '4px', fontFamily: 'monospace', fontSize: '0.8rem', whiteSpace: 'pre-wrap' }}>
              {(() => {
                try {
                  const parsed = JSON.parse(selectedEvent.changePayload || '{}');
                  return JSON.stringify(parsed, null, 2);
                } catch {
                  return selectedEvent.changePayload;
                }
              })()}
            </div>

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: '1rem' }}>
              <div style={{ fontSize: '0.75rem', color: 'var(--color-text-secondary)' }}>
                🔒 Redacted sensitive fields (FR-AUD-003)
              </div>
              <button className="btn btn-primary" onClick={() => setSelectedEvent(null)}>
                Close
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
