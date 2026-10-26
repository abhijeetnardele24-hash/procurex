import React from 'react';

interface StatusBadgeProps {
  status: string;
}

export const StatusBadge: React.FC<StatusBadgeProps> = ({ status }) => {
  let label = status ? status.replace(/_/g, ' ') : '';
  let badgeStyle: React.CSSProperties = {
    background: 'rgba(51, 55, 49, 0.08)',
    color: 'var(--px-text-secondary, #626861)',
    border: '1px solid var(--px-border, rgba(51, 55, 49, 0.16))',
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
  };

  switch (status?.toUpperCase()) {
    case 'ACTIVE':
    case 'APPROVED':
    case 'VERIFIED':
    case 'SUCCESS':
      badgeStyle.background = 'var(--px-success-bg, #E4F2EA)';
      badgeStyle.color = 'var(--px-success, #277A55)';
      badgeStyle.border = '1px solid rgba(39, 122, 85, 0.25)';
      break;
    case 'SUBMITTED':
    case 'UNDER_APPROVAL':
    case 'IN_PROGRESS':
    case 'PENDING':
      badgeStyle.background = 'var(--px-lapis-soft-bg, #E8EDF8)';
      badgeStyle.color = 'var(--px-lapis-primary, #3559A8)';
      badgeStyle.border = '1px solid rgba(53, 89, 168, 0.25)';
      break;
    case 'DRAFT':
    case 'INVITED':
      badgeStyle.background = 'rgba(51, 55, 49, 0.08)';
      badgeStyle.color = 'var(--px-text-secondary, #626861)';
      badgeStyle.border = '1px solid rgba(51, 55, 49, 0.16)';
      break;
    case 'RETURNED_FOR_CORRECTION':
    case 'RETURNED':
    case 'WARNING':
      badgeStyle.background = 'var(--px-warning-bg, #F8ECD1)';
      badgeStyle.color = 'var(--px-warning, #9A650B)';
      badgeStyle.border = '1px solid rgba(154, 101, 11, 0.25)';
      break;
    case 'REJECTED':
    case 'CANCELLED':
    case 'SUSPENDED':
    case 'DELETED':
    case 'FAILURE':
    case 'DENIED':
    case 'EXPIRED':
      badgeStyle.background = 'var(--px-danger-bg, #F7E5E2)';
      badgeStyle.color = 'var(--px-danger, #A83B35)';
      badgeStyle.border = '1px solid rgba(168, 59, 53, 0.25)';
      break;
  }

  return (
    <span className="badge badge-px" style={badgeStyle}>
      {label}
    </span>
  );
};
