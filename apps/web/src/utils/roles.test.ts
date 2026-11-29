import { describe, expect, it } from 'vitest';
import { PERMANENT_ROLES, formatRoleLabel, getPrimaryRoleLabel } from './roles';

describe('Roles Utility (Permanent 4-Role Model)', () => {
  it('defines exactly four permanent canonical roles', () => {
    expect(PERMANENT_ROLES).toHaveLength(4);
    const roleKeys = PERMANENT_ROLES.map((r) => r.value);
    expect(roleKeys).toEqual([
      'ADMINISTRATOR',
      'REQUESTER',
      'APPROVER',
      'VENDOR_USER',
    ]);
  });

  it('formats human-readable labels for canonical roles without raw enum leaks', () => {
    expect(formatRoleLabel('ADMINISTRATOR')).toBe('Procurement Administrator');
    expect(formatRoleLabel('REQUESTER')).toBe('Requester');
    expect(formatRoleLabel('APPROVER')).toBe('Approver');
    expect(formatRoleLabel('VENDOR_USER')).toBe('Vendor User');
  });

  it('gracefully maps legacy SRS aliases to canonical role labels', () => {
    expect(formatRoleLabel('PROCUREMENT_MANAGER')).toBe('Procurement Administrator');
    expect(formatRoleLabel('ORG_ADMIN')).toBe('Procurement Administrator');
    expect(formatRoleLabel('SYSTEM_ADMIN')).toBe('Procurement Administrator');
    expect(formatRoleLabel('AUDITOR')).toBe('Procurement Administrator');
    expect(formatRoleLabel('PROCUREMENT_OFFICER')).toBe('Procurement Administrator');
    expect(formatRoleLabel('BUYER')).toBe('Procurement Administrator');
    expect(formatRoleLabel('DEPARTMENT_HEAD')).toBe('Approver');
    expect(formatRoleLabel('FINANCE_REVIEWER')).toBe('Approver');
    expect(formatRoleLabel('FINANCE_MANAGER')).toBe('Approver');
  });

  it('determines concise, singular primary role title for users', () => {
    expect(getPrimaryRoleLabel(['ADMINISTRATOR'])).toBe('Procurement Administrator');
    expect(getPrimaryRoleLabel(['ADMINISTRATOR', 'REQUESTER'])).toBe('Procurement Administrator');
    expect(getPrimaryRoleLabel(['PROCUREMENT_MANAGER'])).toBe('Procurement Administrator');
    expect(getPrimaryRoleLabel(['APPROVER'])).toBe('Approver');
    expect(getPrimaryRoleLabel(['REQUESTER'])).toBe('Requester');
    expect(getPrimaryRoleLabel(['VENDOR_USER'])).toBe('Vendor User');
    expect(getPrimaryRoleLabel([])).toBe('User');
    expect(getPrimaryRoleLabel(undefined)).toBe('User');
  });
});
