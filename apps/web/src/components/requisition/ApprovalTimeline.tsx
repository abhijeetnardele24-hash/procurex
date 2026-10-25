import React from 'react';
import { ApprovalTimeline as ApprovalTimelineType, ApprovalStep } from '../../types';
import { CheckCircle2, Clock, AlertTriangle, XCircle, CornerDownLeft, Shield } from 'lucide-react';
import { StatusBadge } from '../common/StatusBadge';

interface ApprovalTimelineProps {
  timeline: ApprovalTimelineType | null;
  loading?: boolean;
}

export const ApprovalTimeline: React.FC<ApprovalTimelineProps> = ({ timeline, loading }) => {
  if (loading) {
    return (
      <div className="card border-0 shadow-sm p-4 text-center">
        <div className="spinner-border spinner-border-sm text-primary me-2" role="status" />
        <span className="text-muted">Loading approval timeline...</span>
      </div>
    );
  }

  if (!timeline || !timeline.steps || timeline.steps.length === 0) {
    return (
      <div className="card border-0 shadow-sm p-4 text-center text-muted">
        <Clock size={32} className="mx-auto mb-2 text-secondary" />
        <p className="mb-0">No approval workflow generated yet. Submit the requisition to initiate approval routing.</p>
      </div>
    );
  }

  const getStepIcon = (step: ApprovalStep) => {
    switch (step.status) {
      case 'APPROVED':
        return <CheckCircle2 className="text-success" size={22} />;
      case 'REJECTED':
        return <XCircle className="text-danger" size={22} />;
      case 'RETURNED':
        return <CornerDownLeft className="text-warning" size={22} />;
      case 'IN_PROGRESS':
        return <Clock className="text-primary" size={22} />;
      default:
        return <span className="text-muted fw-bold small">{step.stepOrder}</span>;
    }
  };

  return (
    <div className="card border-0 shadow-sm">
      <div className="card-header bg-white border-bottom py-3 d-flex align-items-center justify-content-between">
        <div className="d-flex align-items-center gap-2">
          <Shield size={18} className="text-primary" />
          <h2 className="h6 mb-0 fw-bold">Approval Timeline & Decision History</h2>
        </div>
        <div className="d-flex align-items-center gap-2">
          <span className="small text-muted">Workflow Status:</span>
          <StatusBadge status={timeline.status} />
        </div>
      </div>

      <div className="card-body p-4">
        <div className="timeline-container position-relative">
          {timeline.steps.map((step, idx) => {
            const isLast = idx === timeline.steps.length - 1;
            const isCurrent = step.stepOrder === timeline.currentStepOrder && step.status === 'IN_PROGRESS';

            return (
              <div key={step.id} className="d-flex gap-3 mb-4 position-relative">
                {/* Step Marker & Vertical Connector */}
                <div className="d-flex flex-column align-items-center" style={{ width: '32px' }}>
                  <div
                    className={`rounded-circle d-flex align-items-center justify-content-center border ${
                      isCurrent
                        ? 'border-primary bg-primary-subtle shadow-sm'
                        : step.status === 'APPROVED'
                        ? 'border-success bg-success-subtle'
                        : step.status === 'REJECTED'
                        ? 'border-danger bg-danger-subtle'
                        : 'border-secondary-subtle bg-light'
                    }`}
                    style={{ width: '36px', height: '36px', zIndex: 2 }}
                  >
                    {getStepIcon(step)}
                  </div>
                  {!isLast && (
                    <div
                      className="border-start flex-grow-1 my-1"
                      style={{
                        width: '2px',
                        minHeight: '40px',
                        borderColor: step.status === 'APPROVED' ? '#027A48' : '#D0D7DE',
                      }}
                    />
                  )}
                </div>

                {/* Step Details Card */}
                <div className="flex-grow-1 border rounded p-3 bg-white shadow-xs">
                  <div className="d-flex align-items-center justify-content-between flex-wrap gap-2 mb-2">
                    <div className="d-flex align-items-center gap-2">
                      <span className="badge bg-light text-secondary border">Step {step.stepOrder}</span>
                      <span className="fw-bold text-dark">{step.stepName}</span>
                      <span className="badge bg-secondary-subtle text-secondary">{step.approverRole}</span>
                    </div>
                    <div className="d-flex align-items-center gap-2">
                      {step.overdue && (
                        <span className="badge bg-danger text-white d-flex align-items-center gap-1">
                          <AlertTriangle size={12} /> Overdue SLA
                        </span>
                      )}
                      <StatusBadge status={step.status} />
                    </div>
                  </div>

                  <div className="row text-muted small g-2 mb-2">
                    <div className="col-auto">
                      <strong>Assigned Approver:</strong>{' '}
                      {step.assignedUserName ? step.assignedUserName : `Role: ${step.approverRole}`}
                    </div>
                    {step.financialLimit && (
                      <div className="col-auto">
                        <strong>Financial Authority Limit:</strong> ${step.financialLimit.toLocaleString()}
                      </div>
                    )}
                    {step.dueDate && (
                      <div className="col-auto">
                        <strong>Due Date:</strong> {new Date(step.dueDate).toLocaleDateString()}
                      </div>
                    )}
                  </div>

                  {/* Decision Records */}
                  {step.decisions && step.decisions.length > 0 && (
                    <div className="mt-3 pt-3 border-top">
                      <div className="small fw-bold text-dark mb-2">Recorded Decisions:</div>
                      {step.decisions.map((dec) => (
                        <div key={dec.id} className="bg-light p-2 rounded small mb-2 border">
                          <div className="d-flex align-items-center justify-content-between mb-1">
                            <div>
                              <strong className="text-dark">{dec.actorName}</strong>{' '}
                              <span className="text-muted">({dec.actingRole})</span>
                              {dec.onBehalfOfName && (
                                <span className="text-secondary ms-1">
                                  on behalf of <strong>{dec.onBehalfOfName}</strong>
                                </span>
                              )}
                            </div>
                            <span className="text-muted" style={{ fontSize: '0.75rem' }}>
                              {new Date(dec.decidedAt).toLocaleString()}
                            </span>
                          </div>
                          {dec.comment && (
                            <div className="fst-italic text-secondary mt-1">
                              "{dec.comment}"
                            </div>
                          )}
                          <div className="text-muted mt-1" style={{ fontSize: '0.7rem' }}>
                            Reviewed Requisition Version: v{dec.requisitionVersion}
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
};
