import React from 'react';
import { CheckCircle2, Clock, FileEdit, RotateCcw, AlertOctagon } from 'lucide-react';

interface StatusBadgeProps {
  status: string;
}

export const StatusBadge: React.FC<StatusBadgeProps> = ({ status }) => {
  const label = status ? status.replace(/_/g, ' ') : '';
  const normalized = status?.toUpperCase() || '';

  const badgeStyle: React.CSSProperties = {
    background: 'rgba(78, 72, 61, 0.08)',
    color: 'var(--px-text-secondary, #52544D)',
    border: '1px solid var(--px-border, rgba(78, 72, 61, 0.16))',
    fontSize: '0.74rem',
    borderRadius: '6px',
    padding: '0.22rem 0.55rem',
    fontWeight: 600,
    textTransform: 'capitalize',
    letterSpacing: '0.01em',
    display: 'inline-flex',
    alignItems: 'center',
    gap: '4px',
    lineHeight: 1.2,
    whiteSpace: 'nowrap',
  };

  let IconComponent = FileEdit;

  switch (normalized) {
    case 'ACTIVE':
    case 'APPROVED':
    case 'VERIFIED':
    case 'SUCCESS':
    case 'AWARDED':
    case 'COMPLETED':
    case 'ISSUED':
    case 'ACKNOWLEDGED':
      badgeStyle.background = 'var(--px-success-bg, #E3F1E9)';
      badgeStyle.color = 'var(--px-success, #1E6643)';
      badgeStyle.border = '1px solid rgba(30, 102, 67, 0.25)';
      IconComponent = CheckCircle2;
      break;
    case 'SUBMITTED':
    case 'UNDER_APPROVAL':
    case 'PENDING_APPROVAL':
    case 'PENDING_REVIEW':
    case 'PENDING_SCAN':
    case 'EVALUATING':
    case 'OPEN':
    case 'IN_PROGRESS':
    case 'PENDING':
    case 'PARTIALLY_RECEIVED':
      badgeStyle.background = 'var(--px-lapis-soft-bg, #E7EEF8)';
      badgeStyle.color = 'var(--px-lapis-primary, #1A5288)';
      badgeStyle.border = '1px solid rgba(26, 82, 136, 0.25)';
      IconComponent = Clock;
      break;
    case 'DRAFT':
    case 'INVITED':
    case 'SCHEDULED':
    case 'CLOSED':
      badgeStyle.background = 'rgba(78, 72, 61, 0.08)';
      badgeStyle.color = 'var(--px-text-secondary, #52544D)';
      badgeStyle.border = '1px solid rgba(78, 72, 61, 0.16)';
      IconComponent = FileEdit;
      break;
    case 'RETURNED_FOR_CORRECTION':
    case 'RETURNED':
    case 'WARNING':
    case 'QUARANTINED':
      badgeStyle.background = 'var(--px-warning-bg, #F8ECD1)';
      badgeStyle.color = 'var(--px-warning, #5C3D06)';
      badgeStyle.border = '1px solid rgba(92, 61, 6, 0.25)';
      IconComponent = RotateCcw;
      break;
    case 'REJECTED':
    case 'CANCELLED':
    case 'SUSPENDED':
    case 'DELETED':
    case 'FAILURE':
    case 'DENIED':
    case 'EXPIRED':
    case 'INFECTED':
    case 'NO_AWARD':
    case 'WITHDRAWN':
      badgeStyle.background = 'var(--px-danger-bg, #F8E7E5)';
      badgeStyle.color = 'var(--px-danger, #9E332D)';
      badgeStyle.border = '1px solid rgba(158, 51, 45, 0.25)';
      IconComponent = AlertOctagon;
      break;
  }

  return (
    <span className="badge badge-px" style={badgeStyle}>
      <IconComponent size={12} aria-hidden="true" className="flex-shrink-0" />
      {label}
    </span>
  );
};
