import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { approvalApi } from '../../api/approvalApi';
import { PendingApprovalTask } from '../../types';
import { ControlStrip } from '../../components/layout/ControlStrip';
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
          <span className="badge bg-primary-subtle text-primary">
            {tasks.length} Pending Actions
          </span>
        }
        breadcrumbs={[{ label: 'ProcureX', href: '/' }, { label: 'Approvals' }]}
        actions={
          <Link to="/approvals/rules" className="btn btn-outline-secondary">
            Manage Approval Rules
          </Link>
        }
      />

      <div className="container-fluid px-4 pb-5">
        {error && (
          <div className="alert alert-danger d-flex align-items-center gap-2 py-2 mb-4" role="alert">
            <AlertTriangle size={18} />
            <div>{error}</div>
          </div>
        )}

        {/* Tabs */}
        <ul className="nav nav-pills mb-4 bg-white p-2 rounded shadow-sm border" style={{ maxWidth: '350px' }}>
          <li className="nav-item flex-grow-1 text-center">
            <button
              className={`nav-link w-100 py-1 ${activeTab === 'pending' ? 'active' : ''}`}
              onClick={() => setActiveTab('pending')}
            >
              Pending Tasks ({tasks.length})
            </button>
          </li>
          <li className="nav-item flex-grow-1 text-center">
            <button
              className={`nav-link w-100 py-1 d-flex align-items-center justify-content-center gap-1 ${
                activeTab === 'overdue' ? 'active bg-danger' : 'text-danger'
              }`}
              onClick={() => setActiveTab('overdue')}
            >
              <AlertTriangle size={14} />
              Overdue ({overdueTasks.length})
            </button>
          </li>
        </ul>

        {/* Task Cards */}
        <div className="card border-0 shadow-sm">
          <div className="table-responsive">
            <table className="table table-hover align-middle mb-0" style={{ fontSize: '0.875rem' }}>
              <thead className="table-light text-uppercase small text-muted">
                <tr>
                  <th className="ps-4">Requisition #</th>
                  <th>Title</th>
                  <th>Requester</th>
                  <th>Step Name</th>
                  <th>Role Required</th>
                  <th className="text-end">Amount</th>
                  <th>SLA Due Date</th>
                  <th className="text-end pe-4">Actions</th>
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
                      <CheckCircle size={32} className="mx-auto text-success mb-2" />
                      <p className="mb-0">No approval tasks awaiting action. You're all caught up!</p>
                    </td>
                  </tr>
                ) : (
                  displayedList.map((task) => (
                    <tr key={task.taskId} className={task.overdue ? 'table-danger-subtle' : ''}>
                      <td className="ps-4 font-monospace fw-bold text-primary">
                        <Link to={`/requisitions/${task.requisitionId}`} className="text-decoration-none">
                          {task.requisitionNumber}
                        </Link>
                      </td>
                      <td className="fw-medium text-dark">{task.requisitionTitle}</td>
                      <td className="text-secondary">{task.requesterName}</td>
                      <td>
                        <span className="badge bg-light text-secondary border">Step {task.stepOrder}: {task.stepName}</span>
                      </td>
                      <td>
                        <span className="badge bg-secondary-subtle text-secondary">{task.approverRole}</span>
                      </td>
                      <td className="text-end fw-bold font-monospace text-dark">
                        ${Number(task.totalAmount).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                      </td>
                      <td>
                        <div className="d-flex align-items-center gap-1">
                          <Clock size={14} className={task.overdue ? 'text-danger' : 'text-muted'} />
                          <span className={task.overdue ? 'text-danger fw-bold' : 'text-muted'}>
                            {task.dueDate ? new Date(task.dueDate).toLocaleDateString() : 'N/A'}
                          </span>
                          {task.overdue && (
                            <span className="badge bg-danger text-white ms-1" style={{ fontSize: '0.65rem' }}>
                              OVERDUE
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="text-end pe-4">
                        <div className="btn-group btn-group-sm">
                          <Link
                            to={`/requisitions/${task.requisitionId}`}
                            className="btn btn-outline-secondary"
                            title="View Requisition"
                          >
                            <Eye size={14} />
                          </Link>
                          <button
                            className="btn btn-outline-success"
                            onClick={() => {
                              setSelectedTask(task);
                              setDecisionType('APPROVE');
                            }}
                            title="Approve"
                          >
                            <CheckCircle size={14} />
                          </button>
                          <button
                            className="btn btn-outline-warning text-dark"
                            onClick={() => {
                              setSelectedTask(task);
                              setDecisionType('RETURN');
                            }}
                            title="Return for Correction"
                          >
                            <CornerDownLeft size={14} />
                          </button>
                          <button
                            className="btn btn-outline-danger"
                            onClick={() => {
                              setSelectedTask(task);
                              setDecisionType('REJECT');
                            }}
                            title="Reject"
                          >
                            <XCircle size={14} />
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
        <div className="modal show d-block" tabIndex={-1} style={{ backgroundColor: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog modal-dialog-centered">
            <div className="modal-content">
              <div className="modal-header">
                <h5 className="modal-title fw-bold">
                  {decisionType === 'APPROVE' && 'Approve Requisition'}
                  {decisionType === 'REJECT' && 'Reject Requisition'}
                  {decisionType === 'RETURN' && 'Return Requisition'}
                </h5>
                <button type="button" className="btn-close" onClick={() => setSelectedTask(null)} />
              </div>
              <div className="modal-body">
                <div className="p-3 bg-light rounded mb-3 small">
                  <div><strong>Requisition:</strong> {selectedTask.requisitionNumber} - {selectedTask.requisitionTitle}</div>
                  <div><strong>Total Amount:</strong> ${Number(selectedTask.totalAmount).toLocaleString(undefined, { minimumFractionDigits: 2 })}</div>
                  <div><strong>Step:</strong> {selectedTask.stepName}</div>
                </div>

                <div className="mb-3">
                  <label className="form-label small fw-semibold">Decision</label>
                  <select
                    className="form-select form-select-sm"
                    value={decisionType}
                    onChange={(e: any) => setDecisionType(e.target.value)}
                  >
                    <option value="APPROVE">Approve</option>
                    <option value="RETURN">Return for Correction (Mandatory Comment)</option>
                    <option value="REJECT">Reject (Terminal State, Mandatory Comment)</option>
                  </select>
                </div>

                <div className="mb-3">
                  <label className="form-label small fw-semibold">
                    Comments {decisionType !== 'APPROVE' && '* (Mandatory)'}
                  </label>
                  <textarea
                    className="form-control form-control-sm"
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
              <div className="modal-footer">
                <button type="button" className="btn btn-secondary" onClick={() => setSelectedTask(null)}>
                  Cancel
                </button>
                <button
                  type="button"
                  className={`btn ${
                    decisionType === 'APPROVE'
                      ? 'btn-success'
                      : decisionType === 'RETURN'
                      ? 'btn-warning text-dark'
                      : 'btn-danger'
                  }`}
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
