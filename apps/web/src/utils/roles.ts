export type ProcurexRole =
  | 'ADMINISTRATOR'
  | 'REQUESTER'
  | 'APPROVER'
  | 'VENDOR_USER';

export const PERMANENT_ROLES: { value: ProcurexRole; label: string; description: string }[] = [
  {
    value: 'ADMINISTRATOR',
    label: 'Procurement Administrator',
    description: 'System and organization configuration, user management, audit log, vendor review, and catalog administration.',
  },
  {
    value: 'REQUESTER',
    label: 'Requester',
    description: 'Create, validate, submit, edit, and track purchase requisitions.',
  },
  {
    value: 'APPROVER',
    label: 'Approver',
    description: 'Review assigned approval tasks, approve, reject, or return requisitions with audit comments.',
  },
  {
    value: 'VENDOR_USER',
    label: 'Vendor User',
    description: 'External supplier portal access, self-service company profile, and document compliance.',
  },
];

export const ROLE_LABELS: Record<string, string> = {
  ADMINISTRATOR: 'Procurement Administrator',
  REQUESTER: 'Requester',
  APPROVER: 'Approver',
  VENDOR_USER: 'Vendor User',
  // Backward compatibility aliases mapped to the 4 canonical roles
  PROCUREMENT_MANAGER: 'Procurement Administrator',
  ORG_ADMIN: 'Procurement Administrator',
  SYSTEM_ADMIN: 'Procurement Administrator',
  AUDITOR: 'Procurement Administrator',
  PROCUREMENT_OFFICER: 'Procurement Administrator',
  BUYER: 'Procurement Administrator',
  DEPARTMENT_HEAD: 'Approver',
  FINANCE_REVIEWER: 'Approver',
  FINANCE_MANAGER: 'Approver',
};

export const formatRoleLabel = (role: string): string => {
  return ROLE_LABELS[role] || role;
};

/**
 * Returns a concise, singular primary role title for a user rather than a noisy cluster of badges.
 */
export const getPrimaryRoleLabel = (roles?: string[]): string => {
  if (!roles || roles.length === 0) return 'User';
  if (roles.includes('ADMINISTRATOR') || roles.includes('PROCUREMENT_MANAGER') || roles.includes('ORG_ADMIN') || roles.includes('SYSTEM_ADMIN')) {
    return 'Procurement Administrator';
  }
  if (roles.includes('APPROVER') || roles.includes('DEPARTMENT_HEAD') || roles.includes('FINANCE_REVIEWER')) {
    return 'Approver';
  }
  if (roles.includes('REQUESTER')) {
    return 'Requester';
  }
  if (roles.includes('VENDOR_USER')) {
    return 'Vendor User';
  }
  return formatRoleLabel(roles[0]);
};
