import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { approvalApi } from '../../api/approvalApi';
import { PendingApprovalTask } from '../../types';
import { ControlStrip } from '../../components/layout/ControlStrip';
import { formatRoleLabel } from '../../utils/roles';
import { AlertTriangle, Clock, CheckCircle, XCircle, CornerDownLeft, Eye } from 'lucide-react';

export const ApprovalInboxView: React.FC = () => {
  const [tasks, setTasks] = useState<PendingApprovalTask[]>([]);
  const [overdueTasks, setOverdueTasks] = useState<PendingApprovalTask[]>([]);
  const [activeTab, setActiveTab] = useState<'pending' | 'overdue'>('pending');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Decision Modal
  const [selectedTask, setSelectedTask] = useState<PendingApprovalTask | null>(null);
  const [decisionType, setDecisionType] = useState<'APPROVE' | 'REJECT' | 'RETURN'>('APPROVE');
  const [decisionComment, setDecisionComment] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const loadTasks = async () => {
    setLoading(true);
    setError(null);
    try {
      const [pending, overdue] = await Promise.all([
        approvalApi.getPendingTasks(),
        approvalApi.getOverdueTasks(),
      ]);
      setTasks(pending);
      setOverdueTasks(overdue);
    } catch (err: any) {
      setError(err.message || 'Failed to load approval tasks');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadTasks();
  }, []);

  const handleDecision = async () => {
    if (!selectedTask) return;
    if ((decisionType === 'REJECT' || decisionType === 'RETURN') && !decisionComment.trim()) {
      setError('Comments are mandatory when rejecting or returning an item');
      return;
    }

    setSubmitting(true);
    try {
      await approvalApi.recordDecision(selectedTask.taskId, decisionType, decisionComment);
      setSelectedTask(null);
      setDecisionComment('');
      loadTasks();
    } catch (err: any) {
      setError(err.message || 'Failed to record approval decision');
    } finally {
      setSubmitting(false);
    }
  };

  const displayedList = activeTab === 'pending' ? tasks : overdueTasks;

  return (
    <div>
      <ControlStrip
        title="Approvals Task Inbox"
        subtitle="Review, approve, return, or reject assigned requisitions"
        badge={
          <span
            className="badge px-2 py-1"
            style={{
              background: 'var(--px-pine-soft-bg, #E2EEE9)',
              color: 'var(--px-pine-primary, #195C4A)',
              border: '1px solid rgba(25, 92, 74, 0.2)',
            }}
          >
            {tasks.length} Pending Actions
          </span>
        }
        breadcrumbs={[{ label: 'ProcureX', href: '/' }, { label: 'Approvals' }]}
        actions={
          <Link to="/approvals/rules" className="btn btn-sm btn-px btn-px-secondary" style={{ height: '34px' }}>
            Manage Approval Rules
          </Link>
        }
      />

      <div className="container-fluid px-4 pb-5">
        {error && (
          <div
            className="alert d-flex align-items-center gap-2 py-2 px-3 mb-4 small"
            role="alert"
            style={{
              background: 'var(--px-danger-bg, #F7E5E2)',
              color: 'var(--px-danger, #A83B35)',
              border: '1px solid rgba(168, 59, 53, 0.25)',
              borderRadius: '8px',
            }}
          >
            <AlertTriangle size={18} className="flex-shrink-0" />
            <div>{error}</div>
          </div>
        )}

        {/* Tab Pills */}
        <div className="d-flex align-items-center gap-2 mb-4">
          <button
            className={`btn btn-sm btn-px ${activeTab === 'pending' ? 'btn-px-primary' : 'btn-px-secondary'}`}
            onClick={() => setActiveTab('pending')}
            style={{ height: '34px', fontSize: '0.82rem' }}
          >
            Pending Tasks ({tasks.length})
          </button>
          <button
            className={`btn btn-sm btn-px ${activeTab === 'overdue' ? 'btn-px-danger' : 'btn-px-secondary'}`}
            onClick={() => setActiveTab('overdue')}
            style={{ height: '34px', fontSize: '0.82rem' }}
          >
            <AlertTriangle size={14} />
            Overdue SLA ({overdueTasks.length})
          </button>
        </div>

        {/* Enterprise Task Table */}
        <div className="table-enterprise-container mb-4">
          <div className="table-scroll">
            <table className="table-enterprise">
              <thead>
                <tr>
                  <th scope="col" className="ps-4">Requisition #</th>
                  <th scope="col">Requisition title</th>
                  <th scope="col">Originating requester</th>
                  <th scope="col">Assigned step</th>
                  <th scope="col">Required authority</th>
                  <th scope="col" className="col-num">Requisition total</th>
                  <th scope="col">SLA due date</th>
                  <th scope="col" className="col-num pe-4">Actions</th>
                </tr>
              </thead>
              <tbody>
                {loading ? (
                  <tr>
                    <td colSpan={8} className="text-center py-5 text-muted">
                      <div className="spinner-border spinner-border-sm text-primary me-2" role="status" />
                      Loading approval tasks...
                    </td>
                  </tr>
                ) : displayedList.length === 0 ? (
                  <tr>
                    <td colSpan={8} className="text-center py-5 text-muted">
                      <CheckCircle size={32} className="mx-auto mb-2" style={{ color: 'var(--px-success, #277A55)' }} />
                      <p className="mb-0 text-secondary" style={{ fontSize: '0.875rem' }}>No approval tasks awaiting action. You're all caught up!</p>
                    </td>
                  </tr>
                ) : (
                  displayedList.map((task) => (
                    <tr key={task.taskId} style={task.overdue ? { background: 'rgba(247, 229, 226, 0.4)' } : {}}>
                      <td className="ps-4 font-monospace fw-semibold" style={{ color: 'var(--px-pine-primary, #195C4A)' }}>
                        <Link to={`/requisitions/${task.requisitionId}`} className="text-decoration-none" style={{ color: 'inherit' }}>
                          {task.requisitionNumber}
                        </Link>
                      </td>
                      <td className="fw-medium text-dark">{task.requisitionTitle}</td>
                      <td className="text-secondary">{task.requesterName}</td>
                      <td>
                        <span
                          className="badge"
                          style={{
                            background: 'rgba(51, 55, 49, 0.08)',
                            color: 'var(--px-text-secondary, #626861)',
                            border: '1px solid var(--px-border, rgba(51, 55, 49, 0.12))',
                            fontSize: '0.74rem',
                          }}
                        >
                          Step {task.stepOrder}: {task.stepName}
                        </span>
                      </td>
                      <td>
                        <span
                          className="badge"
                          style={{
                            background: 'var(--px-pine-soft-bg, #E2EEE9)',
                            color: 'var(--px-pine-primary, #195C4A)',
                            border: '1px solid rgba(25, 92, 74, 0.2)',
                            fontSize: '0.74rem',
                          }}
                        >
                          {formatRoleLabel(task.approverRole)}
                        </span>
                      </td>
                      <td className="col-num num-currency" style={{ color: 'var(--px-ink-primary, #20231F)' }}>
                        ${Number(task.totalAmount).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                      </td>
                      <td>
                        <div className="d-flex align-items-center gap-1">
                          <Clock size={13} style={{ color: task.overdue ? 'var(--px-danger, #A83B35)' : 'var(--px-text-secondary, #626861)' }} />
                          <span style={{ color: task.overdue ? 'var(--px-danger, #A83B35)' : 'inherit', fontSize: '0.8125rem', fontWeight: task.overdue ? 600 : 400 }}>
                            {task.dueDate ? new Date(task.dueDate).toLocaleDateString() : 'N/A'}
                          </span>
                          {task.overdue && (
                            <span
                              className="badge ms-1"
                              style={{
                                background: 'var(--px-danger-bg, #F7E5E2)',
                                color: 'var(--px-danger, #A83B35)',
                                border: '1px solid rgba(168, 59, 53, 0.25)',
                                fontSize: '0.65rem',
                              }}
                            >
                              Overdue
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="col-num pe-4">
                        <div className="d-inline-flex align-items-center gap-1">
                          <Link
                            to={`/requisitions/${task.requisitionId}`}
                            className="btn btn-sm btn-px btn-px-secondary"
                            title="View Requisition"
                            style={{ height: '30px', padding: '0 8px' }}
                          >
                            <Eye size={13} />
                          </Link>
                          <button
                            className="btn btn-sm btn-px btn-px-success"
                            onClick={() => {
                              setSelectedTask(task);
                              setDecisionType('APPROVE');
                            }}
                            title="Approve"
                            style={{ height: '30px', padding: '0 8px' }}
                          >
                            <CheckCircle size={13} />
                          </button>
                          <button
                            className="btn btn-sm btn-px btn-px-secondary"
                            onClick={() => {
                              setSelectedTask(task);
                              setDecisionType('RETURN');
                            }}
                            title="Return for Correction"
                            style={{ height: '30px', padding: '0 8px', color: 'var(--px-warning, #9A650B)', borderColor: 'var(--px-warning, #9A650B)' }}
                          >
                            <CornerDownLeft size={13} />
                          </button>
                          <button
                            className="btn btn-sm btn-px btn-px-danger"
                            onClick={() => {
                              setSelectedTask(task);
                              setDecisionType('REJECT');
                            }}
                            title="Reject"
                            style={{ height: '30px', padding: '0 8px' }}
                          >
                            <XCircle size={13} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      </div>

      {/* Decision Modal */}
      {selectedTask && (
        <div
          className="modal show d-block"
          tabIndex={-1}
          style={{ backgroundColor: 'rgba(32, 35, 31, 0.45)', backdropFilter: 'blur(8px)', WebkitBackdropFilter: 'blur(8px)' }}
        >
          <div className="modal-dialog modal-dialog-centered">
            <div className="modal-content border-0 shadow-lg" style={{ borderRadius: '14px', background: '#FBFAF7', border: '1px solid var(--px-border, rgba(51, 55, 49, 0.16))' }}>
              <div className="modal-header border-bottom py-3 px-4">
                <h5 className="modal-title fw-bold" style={{ color: 'var(--px-ink-primary, #20231F)', fontSize: '1.1rem' }}>
                  {decisionType === 'APPROVE' && 'Approve Requisition'}
                  {decisionType === 'REJECT' && 'Reject Requisition'}
                  {decisionType === 'RETURN' && 'Return Requisition'}
                </h5>
                <button type="button" className="btn-close" onClick={() => setSelectedTask(null)} />
              </div>
              <div className="modal-body p-4">
                <div
                  className="p-3 rounded mb-3 small"
                  style={{ background: 'rgba(234, 227, 215, 0.4)', border: '1px solid var(--px-border, rgba(51, 55, 49, 0.12))' }}
                >
                  <div><strong className="text-dark">Requisition:</strong> {selectedTask.requisitionNumber} - {selectedTask.requisitionTitle}</div>
                  <div><strong className="text-dark">Total Amount:</strong> ${Number(selectedTask.totalAmount).toLocaleString(undefined, { minimumFractionDigits: 2 })}</div>
                  <div><strong className="text-dark">Workflow Step:</strong> {selectedTask.stepName}</div>
                </div>

                <div className="mb-3">
                  <label className="form-label-px">Decision Action</label>
                  <select
                    className="form-control-px"
                    value={decisionType}
                    onChange={(e: any) => setDecisionType(e.target.value)}
                    style={{ background: '#FFFFFF' }}
                  >
                    <option value="APPROVE">Approve</option>
                    <option value="RETURN">Return for Correction (Mandatory Comment)</option>
                    <option value="REJECT">Reject (Terminal State, Mandatory Comment)</option>
                  </select>
                </div>

                <div className="mb-3">
                  <label className="form-label-px">
                    Comments {decisionType !== 'APPROVE' && <span className="required-star">* (Mandatory)</span>}
                  </label>
                  <textarea
                    className="form-control-px"
                    rows={3}
                    placeholder={
                      decisionType === 'APPROVE'
                        ? 'Optional approval comments...'
                        : 'Explain required changes or reasons for rejection...'
                    }
                    value={decisionComment}
                    onChange={(e) => setDecisionComment(e.target.value)}
                    required={decisionType !== 'APPROVE'}
                  />
                </div>
              </div>
              <div className="modal-footer border-top py-3 px-4">
                <button type="button" className="btn btn-sm btn-px btn-px-secondary" onClick={() => setSelectedTask(null)}>
                  Cancel
                </button>
                <button
                  type="button"
                  className={`btn btn-sm btn-px ${
                    decisionType === 'APPROVE'
                      ? 'btn-px-success'
                      : decisionType === 'RETURN'
                      ? 'btn-px-secondary'
                      : 'btn-px-danger'
                  }`}
                  style={decisionType === 'RETURN' ? { borderColor: 'var(--px-warning, #9A650B)', color: 'var(--px-warning, #9A650B)' } : {}}
                  disabled={submitting || (decisionType !== 'APPROVE' && !decisionComment.trim())}
                  onClick={handleDecision}
                >
                  {submitting ? 'Recording...' : `Confirm ${decisionType}`}
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
