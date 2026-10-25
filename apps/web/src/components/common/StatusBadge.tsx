import React from 'react';

interface StatusBadgeProps {
  status: string;
}

export const StatusBadge: React.FC<StatusBadgeProps> = ({ status }) => {
  let badgeClass = 'bg-secondary text-white';
  let label = status.replace(/_/g, ' ');

  switch (status.toUpperCase()) {
    case 'ACTIVE':
    case 'APPROVED':
    case 'VERIFIED':
    case 'SUCCESS':
      badgeClass = 'bg-success-subtle text-success border border-success-subtle';
      break;
    case 'SUBMITTED':
    case 'UNDER_APPROVAL':
    case 'IN_PROGRESS':
    case 'PENDING':
      badgeClass = 'bg-primary-subtle text-primary border border-primary-subtle';
      break;
    case 'DRAFT':
    case 'INVITED':
      badgeClass = 'bg-secondary-subtle text-secondary border border-secondary-subtle';
      break;
    case 'RETURNED_FOR_CORRECTION':
    case 'RETURNED':
    case 'WARNING':
      badgeClass = 'bg-warning-subtle text-warning-emphasis border border-warning-subtle';
      break;
    case 'REJECTED':
    case 'CANCELLED':
    case 'SUSPENDED':
    case 'DELETED':
    case 'FAILURE':
    case 'DENIED':
    case 'EXPIRED':
      badgeClass = 'bg-danger-subtle text-danger border border-danger-subtle';
      break;
  }

  return (
    <span className={`badge px-2 py-1 fw-semibold text-uppercase ${badgeClass}`} style={{ fontSize: '0.75rem', letterSpacing: '0.02em' }}>
      {label}
    </span>
  );
};
