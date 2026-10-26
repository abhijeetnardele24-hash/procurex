export type ProcurexRole =
  | 'ADMINISTRATOR'
  | 'REQUESTER'
  | 'APPROVER'
  | 'PROCUREMENT_MANAGER'
  | 'VENDOR_USER';

export const PERMANENT_ROLES: { value: ProcurexRole; label: string; description: string }[] = [
  {
    value: 'ADMINISTRATOR',
    label: 'Administrator',
    description: 'System configuration, organization settings, user management, and audit log access.',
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
    value: 'PROCUREMENT_MANAGER',
    label: 'Procurement Manager',
    description: 'Procurement operations, catalog management, vendor governance, and directory oversight.',
  },
  {
    value: 'VENDOR_USER',
    label: 'Vendor',
    description: 'External supplier portal access, self-service company profile, and document compliance.',
  },
];

export const ROLE_LABELS: Record<string, string> = {
  ADMINISTRATOR: 'Administrator',
  REQUESTER: 'Requester',
  APPROVER: 'Approver',
  PROCUREMENT_MANAGER: 'Procurement Manager',
  VENDOR_USER: 'Vendor',
  // Backward compatibility aliases
  ORG_ADMIN: 'Administrator',
  SYSTEM_ADMIN: 'Administrator',
  AUDITOR: 'Administrator',
  DEPARTMENT_HEAD: 'Approver',
  FINANCE_REVIEWER: 'Approver',
  FINANCE_MANAGER: 'Approver',
  PROCUREMENT_OFFICER: 'Procurement Manager',
  BUYER: 'Procurement Manager',
};

export const formatRoleLabel = (role: string): string => {
  return ROLE_LABELS[role] || role;
};

/**
 * Returns a concise, singular primary role title for a user rather than a noisy cluster of badges.
 */
export const getPrimaryRoleLabel = (roles?: string[]): string => {
  if (!roles || roles.length === 0) return 'User';
  if (roles.includes('ADMINISTRATOR') || roles.includes('ORG_ADMIN') || roles.includes('SYSTEM_ADMIN')) {
    return 'Administrator';
  }
  if (roles.includes('PROCUREMENT_MANAGER') || roles.includes('PROCUREMENT_OFFICER')) {
    return 'Procurement Manager';
  }
  if (roles.includes('APPROVER') || roles.includes('DEPARTMENT_HEAD') || roles.includes('FINANCE_REVIEWER')) {
    return 'Approver';
  }
  if (roles.includes('REQUESTER')) {
    return 'Requester';
  }
  if (roles.includes('VENDOR_USER')) {
    return 'Vendor';
  }
  return formatRoleLabel(roles[0]);
};
