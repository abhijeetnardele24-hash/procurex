import { describe, expect, it } from 'vitest';
import { PERMANENT_ROLES, formatRoleLabel, getPrimaryRoleLabel } from './roles';

describe('Roles Utility (Consolidated 5-Role Model)', () => {
  it('defines exactly five permanent canonical roles', () => {
    expect(PERMANENT_ROLES).toHaveLength(5);
    const roleKeys = PERMANENT_ROLES.map((r) => r.value);
    expect(roleKeys).toEqual([
      'ADMINISTRATOR',
      'REQUESTER',
      'APPROVER',
      'PROCUREMENT_MANAGER',
      'VENDOR_USER',
    ]);
  });

  it('formats human-readable labels for canonical roles without raw enum leaks', () => {
    expect(formatRoleLabel('ADMINISTRATOR')).toBe('Administrator');
    expect(formatRoleLabel('REQUESTER')).toBe('Requester');
    expect(formatRoleLabel('APPROVER')).toBe('Approver');
    expect(formatRoleLabel('PROCUREMENT_MANAGER')).toBe('Procurement Manager');
    expect(formatRoleLabel('VENDOR_USER')).toBe('Vendor');
  });

  it('gracefully maps legacy SRS aliases to canonical role labels', () => {
    expect(formatRoleLabel('ORG_ADMIN')).toBe('Administrator');
    expect(formatRoleLabel('SYSTEM_ADMIN')).toBe('Administrator');
    expect(formatRoleLabel('AUDITOR')).toBe('Administrator');
    expect(formatRoleLabel('DEPARTMENT_HEAD')).toBe('Approver');
    expect(formatRoleLabel('FINANCE_REVIEWER')).toBe('Approver');
    expect(formatRoleLabel('FINANCE_MANAGER')).toBe('Approver');
    expect(formatRoleLabel('PROCUREMENT_OFFICER')).toBe('Procurement Manager');
    expect(formatRoleLabel('BUYER')).toBe('Procurement Manager');
  });

  it('determines concise, singular primary role title for users', () => {
    expect(getPrimaryRoleLabel(['ADMINISTRATOR'])).toBe('Administrator');
    expect(getPrimaryRoleLabel(['ADMINISTRATOR', 'REQUESTER'])).toBe('Administrator');
    expect(getPrimaryRoleLabel(['PROCUREMENT_MANAGER'])).toBe('Procurement Manager');
    expect(getPrimaryRoleLabel(['APPROVER'])).toBe('Approver');
    expect(getPrimaryRoleLabel(['REQUESTER'])).toBe('Requester');
    expect(getPrimaryRoleLabel(['VENDOR_USER'])).toBe('Vendor');
    expect(getPrimaryRoleLabel([])).toBe('User');
    expect(getPrimaryRoleLabel(undefined)).toBe('User');
  });
});
