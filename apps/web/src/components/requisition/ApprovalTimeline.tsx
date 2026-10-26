import React from 'react';
import { ApprovalTimeline as ApprovalTimelineType, ApprovalStep } from '../../types';
import { CheckCircle2, Clock, AlertTriangle, XCircle, CornerDownLeft, Shield } from 'lucide-react';
import { StatusBadge } from '../common/StatusBadge';
import { formatRoleLabel } from '../../utils/roles';

interface ApprovalTimelineProps {
  timeline: ApprovalTimelineType | null;
  loading?: boolean;
}

export const ApprovalTimeline: React.FC<ApprovalTimelineProps> = ({ timeline, loading }) => {
  if (loading) {
    return (
      <div className="card surface-card border-0 p-4 text-center">
        <div className="spinner-border spinner-border-sm text-primary me-2" role="status" />
        <span className="text-secondary">Loading approval timeline...</span>
      </div>
    );
  }

  if (!timeline || !timeline.steps || timeline.steps.length === 0) {
    return (
      <div className="card surface-card border-0 p-4 text-center text-muted" style={{ background: '#FBFAF7', borderRadius: '12px' }}>
        <Clock size={32} className="mx-auto mb-2 text-secondary" />
        <p className="mb-0 text-secondary" style={{ fontSize: '0.875rem' }}>No approval workflow generated yet. Submit the requisition to initiate approval routing.</p>
      </div>
    );
  }

  const getStepIcon = (step: ApprovalStep) => {
    switch (step.status) {
      case 'APPROVED':
        return <CheckCircle2 size={20} style={{ color: 'var(--px-success, #277A55)' }} />;
      case 'REJECTED':
        return <XCircle size={20} style={{ color: 'var(--px-danger, #A83B35)' }} />;
      case 'RETURNED':
        return <CornerDownLeft size={20} style={{ color: 'var(--px-warning, #9A650B)' }} />;
      case 'IN_PROGRESS':
        return <Clock size={20} style={{ color: 'var(--px-lapis-primary, #3559A8)' }} />;
      default:
        return <span className="text-secondary fw-bold small">{step.stepOrder}</span>;
    }
  };

  return (
    <div className="card surface-card border-0 mb-4" style={{ background: '#FBFAF7', borderRadius: '12px' }}>
      <div className="card-header border-bottom py-3 px-4 d-flex align-items-center justify-content-between" style={{ background: 'transparent' }}>
        <div className="d-flex align-items-center gap-2">
          <Shield size={18} style={{ color: 'var(--px-pine-primary, #195C4A)' }} />
          <h2 className="h6 mb-0 fw-bold" style={{ color: 'var(--px-ink-primary, #20231F)' }}>Approval Sequence & Governance Trail</h2>
        </div>
        <div className="d-flex align-items-center gap-2">
          <span className="small text-secondary">Workflow Status:</span>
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
                    className="rounded-circle d-flex align-items-center justify-content-center shadow-xs"
                    style={{
                      width: '36px',
                      height: '36px',
                      zIndex: 2,
                      background: isCurrent
                        ? 'var(--px-lapis-soft-bg, #E8EDF8)'
                        : step.status === 'APPROVED'
                        ? 'var(--px-success-bg, #E4F2EA)'
                        : step.status === 'REJECTED'
                        ? 'var(--px-danger-bg, #F7E5E2)'
                        : '#FBFAF7',
                      border: isCurrent
                        ? '2px solid var(--px-lapis-primary, #3559A8)'
                        : step.status === 'APPROVED'
                        ? '2px solid var(--px-success, #277A55)'
                        : step.status === 'REJECTED'
                        ? '2px solid var(--px-danger, #A83B35)'
                        : '1px solid var(--px-border, rgba(51, 55, 49, 0.2))',
                    }}
                  >
                    {getStepIcon(step)}
                  </div>
                  {!isLast && (
                    <div
                      className="flex-grow-1 my-1"
                      style={{
                        width: '2px',
                        minHeight: '40px',
                        backgroundColor: step.status === 'APPROVED' ? 'var(--px-success, #277A55)' : 'var(--px-border, rgba(51, 55, 49, 0.16))',
                      }}
                    />
                  )}
                </div>

                {/* Step Details Card */}
                <div
                  className="flex-grow-1 p-3 shadow-xs"
                  style={{
                    background: '#FFFFFF',
                    border: '1px solid var(--px-border, rgba(51, 55, 49, 0.14))',
                    borderRadius: '10px',
                  }}
                >
                  <div className="d-flex align-items-center justify-content-between flex-wrap gap-2 mb-2">
                    <div className="d-flex align-items-center gap-2">
                      <span
                        className="badge"
                        style={{
                          background: 'rgba(51, 55, 49, 0.08)',
                          color: 'var(--px-text-secondary, #626861)',
                          border: '1px solid var(--px-border, rgba(51, 55, 49, 0.12))',
                          fontSize: '0.74rem',
                        }}
                      >
                        Step {step.stepOrder}
                      </span>
                      <span className="fw-bold" style={{ color: 'var(--px-ink-primary, #20231F)', fontSize: '0.9rem' }}>{step.stepName}</span>
                      <span
                        className="badge"
                        style={{
                          background: 'var(--px-pine-soft-bg, #E2EEE9)',
                          color: 'var(--px-pine-primary, #195C4A)',
                          fontSize: '0.74rem',
                          border: '1px solid rgba(25, 92, 74, 0.2)',
                        }}
                      >
                        {formatRoleLabel(step.approverRole)}
                      </span>
                    </div>
                    <div className="d-flex align-items-center gap-2">
                      {step.overdue && (
                        <span
                          className="badge d-flex align-items-center gap-1"
                          style={{
                            background: 'var(--px-danger-bg, #F7E5E2)',
                            color: 'var(--px-danger, #A83B35)',
                            border: '1px solid rgba(168, 59, 53, 0.25)',
                            fontSize: '0.7rem',
                          }}
                        >
                          <AlertTriangle size={11} /> Overdue SLA
                        </span>
                      )}
                      <StatusBadge status={step.status} />
                    </div>
                  </div>

                  <div className="row text-secondary small g-2 mb-2" style={{ fontSize: '0.8125rem' }}>
                    <div className="col-auto">
                      <strong className="text-dark">Assigned Approver:</strong>{' '}
                      {step.assignedUserName ? step.assignedUserName : `Role: ${formatRoleLabel(step.approverRole)}`}
                    </div>
                    {step.financialLimit && (
                      <div className="col-auto">
                        <strong className="text-dark">Financial Limit:</strong> ${step.financialLimit.toLocaleString()}
                      </div>
                    )}
                    {step.dueDate && (
                      <div className="col-auto">
                        <strong className="text-dark">Due Date:</strong> {new Date(step.dueDate).toLocaleDateString()}
                      </div>
                    )}
                  </div>

                  {/* Decision Records */}
                  {step.decisions && step.decisions.length > 0 && (
                    <div className="mt-3 pt-3 border-top" style={{ borderColor: 'var(--px-border, rgba(51, 55, 49, 0.12))' }}>
                      <div className="small fw-semibold text-dark mb-2">Recorded Decisions:</div>
                      {step.decisions.map((dec) => (
                        <div
                          key={dec.id}
                          className="p-2 rounded small mb-2"
                          style={{
                            background: 'rgba(234, 227, 215, 0.3)',
                            border: '1px solid var(--px-border, rgba(51, 55, 49, 0.12))',
                          }}
                        >
                          <div className="d-flex align-items-center justify-content-between mb-1">
                            <div>
                              <strong className="text-dark">{dec.actorName}</strong>{' '}
                              <span className="text-secondary">({formatRoleLabel(dec.actingRole)})</span>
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
                            <div className="fst-italic mt-1" style={{ color: 'var(--px-ink-primary, #20231F)' }}>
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
