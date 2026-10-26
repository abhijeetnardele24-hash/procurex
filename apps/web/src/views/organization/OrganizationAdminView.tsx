import React, { useEffect, useState } from 'react';
import { organizationApi } from '../../api/organizationApi';
import { Department, Location, User, Delegation } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';
import { PERMANENT_ROLES, getPrimaryRoleLabel } from '../../utils/roles';

export const OrganizationAdminView: React.FC = () => {
  const [activeTab, setActiveTab] = useState<'USERS' | 'DEPARTMENTS' | 'LOCATIONS' | 'DELEGATIONS'>('USERS');

  const [departments, setDepartments] = useState<Department[]>([]);
  const [locations, setLocations] = useState<Location[]>([]);
  const [users, setUsers] = useState<User[]>([]);
  const [delegations, setDelegations] = useState<Delegation[]>([]);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  // Modals
  const [showDeptModal, setShowDeptModal] = useState(false);
  const [showLocModal, setShowLocModal] = useState(false);
  const [showInviteModal, setShowInviteModal] = useState(false);
  const [showDelegationModal, setShowDelegationModal] = useState(false);

  // Forms
  const [newDept, setNewDept] = useState({ code: '', name: '' });
  const [newLoc, setNewLoc] = useState({ code: '', name: '' });
  const [newInvite, setNewInvite] = useState({
    email: '',
    firstName: '',
    lastName: '',
    roles: ['REQUESTER'],
    departmentId: '',
  });
  const [inviteResult, setInviteResult] = useState<{ token: string; link: string } | null>(null);

  const [newDelegation, setNewDelegation] = useState({
    delegateUserId: '',
    startDate: '',
    endDate: '',
    reason: '',
    roles: ['APPROVER'],
  });

  const [submitting, setSubmitting] = useState(false);

  const loadData = async () => {
    setLoading(true);
    setError(null);
    try {
      const [deptList, locList, userList, delegationList] = await Promise.all([
        organizationApi.listDepartments(),
        organizationApi.listLocations(),
        organizationApi.listUsers(),
        organizationApi.listDelegations(),
      ]);
      setDepartments(deptList);
      setLocations(locList);
      setUsers(userList);
      setDelegations(delegationList);
    } catch (err: any) {
      setError(err.message || 'Failed to load organization governance master');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleCreateDept = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await organizationApi.createDepartment(newDept.code, newDept.name);
      setSuccess(`Department "${newDept.name}" created.`);
      setShowDeptModal(false);
      setNewDept({ code: '', name: '' });
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to create department');
    } finally {
      setSubmitting(false);
    }
  };

  const handleCreateLoc = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await organizationApi.createLocation(newLoc.code, newLoc.name);
      setSuccess(`Location "${newLoc.name}" created.`);
      setShowLocModal(false);
      setNewLoc({ code: '', name: '' });
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to create location');
    } finally {
      setSubmitting(false);
    }
  };

  const handleInviteUser = async (e: React.FormEvent) => {
    e.preventDefault();
    if (newInvite.roles.length === 0) {
      setError('At least one role must be assigned.');
      return;
    }
    if (newInvite.roles.length > 3) {
      setError('Role Limit Exceeded: Users cannot be assigned more than 3 simultaneous roles (FR-ORG-004).');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const res = await organizationApi.inviteUser({
        email: newInvite.email,
        firstName: newInvite.firstName,
        lastName: newInvite.lastName,
        roles: newInvite.roles,
        departmentId: newInvite.departmentId || undefined,
      });
      const link = `${window.location.origin}/accept-invitation?token=${res.token}`;
      setInviteResult({ token: res.token, link });
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to send user invitation');
    } finally {
      setSubmitting(false);
    }
  };

  const handleCreateDelegation = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await organizationApi.createDelegation({
        delegateUserId: newDelegation.delegateUserId,
        startDate: newDelegation.startDate,
        endDate: newDelegation.endDate,
        reason: newDelegation.reason,
        roles: newDelegation.roles,
      });
      setSuccess('Approval authority delegation successfully registered with dual audit attribution (FR-ORG-005).');
      setShowDelegationModal(false);
      setNewDelegation({ delegateUserId: '', startDate: '', endDate: '', reason: '', roles: ['APPROVER'] });
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to create delegation');
    } finally {
      setSubmitting(false);
    }
  };

  const handleRevokeDelegation = async (id: string) => {
    try {
      await organizationApi.revokeDelegation(id);
      setSuccess('Delegation authority revoked.');
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to revoke delegation');
    }
  };

  const toggleInviteRole = (role: string) => {
    if (newInvite.roles.includes(role)) {
      setNewInvite({ ...newInvite, roles: newInvite.roles.filter((r) => r !== role) });
    } else {
      if (newInvite.roles.length >= 3) {
        setError('A maximum of 3 concurrent roles per user is enforced (FR-ORG-004).');
        return;
      }
      setNewInvite({ ...newInvite, roles: [...newInvite.roles, role] });
    }
  };

  return (
    <div className="view-container">
      <div className="view-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.5rem' }}>
        <div>
          <h1 style={{ margin: 0, fontSize: '1.5rem', fontWeight: 600 }}>Organization & Access Governance</h1>
          <p style={{ margin: '0.25rem 0 0', color: 'var(--color-text-secondary)', fontSize: '0.875rem' }}>
            Manage departments, facilities, user roles, and approval delegations (FR-ORG-001..006).
          </p>
        </div>
        <div>
          {activeTab === 'USERS' && (
            <button
              className="btn btn-primary"
              onClick={() => {
                setInviteResult(null);
                setShowInviteModal(true);
              }}
              id="btn-invite-user"
            >
              + Invite Team Member
            </button>
          )}
          {activeTab === 'DEPARTMENTS' && (
            <button className="btn btn-primary" onClick={() => setShowDeptModal(true)}>
              + Add Department
            </button>
          )}
          {activeTab === 'LOCATIONS' && (
            <button className="btn btn-primary" onClick={() => setShowLocModal(true)}>
              + Add Operating Location
            </button>
          )}
          {activeTab === 'DELEGATIONS' && (
            <button className="btn btn-primary" onClick={() => setShowDelegationModal(true)}>
              + Delegate Approval Authority
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="alert alert-danger" style={{ marginBottom: '1rem', padding: '0.75rem 1rem', background: '#fee2e2', color: '#991b1b', borderRadius: '4px' }}>
          {error}
        </div>
      )}

      {success && (
        <div className="alert alert-success" style={{ marginBottom: '1rem', padding: '0.75rem 1rem', background: '#dcfce7', color: '#166534', borderRadius: '4px' }}>
          {success}
        </div>
      )}

      {/* Tabs */}
      <div style={{ display: 'flex', gap: '0.5rem', borderBottom: '1px solid var(--color-border)', marginBottom: '1.5rem' }}>
        <button
          onClick={() => setActiveTab('USERS')}
          style={{
            padding: '0.5rem 1rem',
            background: 'none',
            border: 'none',
            borderBottom: activeTab === 'USERS' ? '2px solid var(--color-primary)' : '2px solid transparent',
            color: activeTab === 'USERS' ? 'var(--color-primary)' : 'var(--color-text-secondary)',
            fontWeight: 600,
            cursor: 'pointer',
          }}
        >
          User Directory ({users.length})
        </button>
        <button
          onClick={() => setActiveTab('DEPARTMENTS')}
          style={{
            padding: '0.5rem 1rem',
            background: 'none',
            border: 'none',
            borderBottom: activeTab === 'DEPARTMENTS' ? '2px solid var(--color-primary)' : '2px solid transparent',
            color: activeTab === 'DEPARTMENTS' ? 'var(--color-primary)' : 'var(--color-text-secondary)',
            fontWeight: 600,
            cursor: 'pointer',
          }}
        >
          Departments ({departments.length})
        </button>
        <button
          onClick={() => setActiveTab('LOCATIONS')}
          style={{
            padding: '0.5rem 1rem',
            background: 'none',
            border: 'none',
            borderBottom: activeTab === 'LOCATIONS' ? '2px solid var(--color-primary)' : '2px solid transparent',
            color: activeTab === 'LOCATIONS' ? 'var(--color-primary)' : 'var(--color-text-secondary)',
            fontWeight: 600,
            cursor: 'pointer',
          }}
        >
          Operating Locations ({locations.length})
        </button>
        <button
          onClick={() => setActiveTab('DELEGATIONS')}
          style={{
            padding: '0.5rem 1rem',
            background: 'none',
            border: 'none',
            borderBottom: activeTab === 'DELEGATIONS' ? '2px solid var(--color-primary)' : '2px solid transparent',
            color: activeTab === 'DELEGATIONS' ? 'var(--color-primary)' : 'var(--color-text-secondary)',
            fontWeight: 600,
            cursor: 'pointer',
          }}
        >
          Authority Delegations ({delegations.length})
        </button>
      </div>

      {loading ? (
        <div style={{ textAlign: 'center', padding: '3rem', color: 'var(--color-text-secondary)' }}>
          Loading organizational data...
        </div>
      ) : activeTab === 'USERS' ? (
        /* Users Table */
        <div className="card" style={{ background: 'var(--color-surface)', borderRadius: '6px', border: '1px solid var(--color-border)', overflowX: 'auto' }}>
          <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Full Name</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Email Address</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Assigned Roles (Max 3)</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Department</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>MFA Status</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Status</th>
              </tr>
            </thead>
            <tbody>
              {users.map((u) => {
                const dept = departments.find((d) => d.id === u.departmentId);
                return (
                  <tr key={u.id} style={{ borderBottom: '1px solid var(--color-border)' }}>
                    <td style={{ padding: '0.75rem 1rem', fontWeight: 600 }}>
                      {u.firstName} {u.lastName}
                    </td>
                    <td style={{ padding: '0.75rem 1rem', fontFamily: 'monospace', fontSize: '0.85rem' }}>
                      {u.email}
                    </td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      <span
                        className="badge badge-secondary"
                        style={{
                          padding: '0.2rem 0.6rem',
                          borderRadius: '4px',
                          background: 'var(--color-bg-secondary)',
                          fontSize: '0.8rem',
                          fontWeight: 600,
                          color: 'var(--color-text-primary)'
                        }}
                      >
                        {getPrimaryRoleLabel(u.roles)}
                      </span>
                    </td>
                    <td style={{ padding: '0.75rem 1rem', color: 'var(--color-text-secondary)' }}>
                      {dept ? dept.name : '—'}
                    </td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      {u.mfaEnabled ? (
                        <span style={{ color: '#166534', fontWeight: 500, fontSize: '0.85rem' }}>✓ TOTP Active</span>
                      ) : (
                        <span style={{ color: 'var(--color-text-secondary)', fontSize: '0.85rem' }}>Not Configured</span>
                      )}
                    </td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      <StatusBadge status={u.status} />
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      ) : activeTab === 'DEPARTMENTS' ? (
        /* Departments Table */
        <div className="card" style={{ background: 'var(--color-surface)', borderRadius: '6px', border: '1px solid var(--color-border)', overflowX: 'auto' }}>
          <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Dept Code</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Department Name</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Status</th>
              </tr>
            </thead>
            <tbody>
              {departments.map((d) => (
                <tr key={d.id} style={{ borderBottom: '1px solid var(--color-border)' }}>
                  <td style={{ padding: '0.75rem 1rem', fontFamily: 'monospace', fontWeight: 600 }}>{d.code}</td>
                  <td style={{ padding: '0.75rem 1rem' }}>{d.name}</td>
                  <td style={{ padding: '0.75rem 1rem' }}>
                    <StatusBadge status={d.status} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : activeTab === 'LOCATIONS' ? (
        /* Locations Table */
        <div className="card" style={{ background: 'var(--color-surface)', borderRadius: '6px', border: '1px solid var(--color-border)', overflowX: 'auto' }}>
          <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Location Code</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Facility / Site Name</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Status</th>
              </tr>
            </thead>
            <tbody>
              {locations.map((l) => (
                <tr key={l.id} style={{ borderBottom: '1px solid var(--color-border)' }}>
                  <td style={{ padding: '0.75rem 1rem', fontFamily: 'monospace', fontWeight: 600 }}>{l.code}</td>
                  <td style={{ padding: '0.75rem 1rem' }}>{l.name}</td>
                  <td style={{ padding: '0.75rem 1rem' }}>
                    <StatusBadge status={l.status} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        /* Delegations Table */
        <div>
          <div className="alert alert-info" style={{ background: '#eff6ff', color: '#1e40af', padding: '0.75rem 1rem', borderRadius: '4px', marginBottom: '1rem', border: '1px solid #bfdbfe' }}>
            <strong>Dual-Actor Audit Principle (FR-ORG-005):</strong> When a delegate acts on an approval, the system records both the acting delegate and the delegator user in the immutable audit trail.
          </div>
          <div className="card" style={{ background: 'var(--color-surface)', borderRadius: '6px', border: '1px solid var(--color-border)', overflowX: 'auto' }}>
            <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Delegator</th>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Acting Delegate</th>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Delegated Roles</th>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Effective Period</th>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Justification</th>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Status</th>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)', textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {delegations.length === 0 ? (
                  <tr>
                    <td colSpan={7} style={{ textAlign: 'center', padding: '2rem', color: 'var(--color-text-secondary)' }}>
                      No active or historical authority delegations.
                    </td>
                  </tr>
                ) : (
                  delegations.map((del) => (
                    <tr key={del.id} style={{ borderBottom: '1px solid var(--color-border)' }}>
                      <td style={{ padding: '0.75rem 1rem', fontWeight: 600 }}>{del.delegatorName || del.delegatorUserId}</td>
                      <td style={{ padding: '0.75rem 1rem' }}>{del.delegateName || del.delegateUserId}</td>
                      <td style={{ padding: '0.75rem 1rem' }}>
                        {del.delegatedRoles?.join(', ')}
                      </td>
                      <td style={{ padding: '0.75rem 1rem', fontSize: '0.85rem' }}>
                        {del.startDate} to {del.endDate}
                      </td>
                      <td style={{ padding: '0.75rem 1rem', color: 'var(--color-text-secondary)', fontSize: '0.85rem' }}>
                        {del.reason}
                      </td>
                      <td style={{ padding: '0.75rem 1rem' }}>
                        <StatusBadge status={del.status} />
                      </td>
                      <td style={{ padding: '0.75rem 1rem', textAlign: 'right' }}>
                        {del.status === 'ACTIVE' && (
                          <button
                            className="btn btn-sm btn-outline"
                            onClick={() => handleRevokeDelegation(del.id)}
                            style={{ fontSize: '0.75rem', color: '#991b1b' }}
                          >
                            Revoke
                          </button>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Modal: Invite User */}
      {showInviteModal && (
        <div className="modal-backdrop" style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1000 }}>
          <div className="modal-card" style={{ background: 'var(--color-surface)', borderRadius: '8px', padding: '1.5rem', width: '100%', maxWidth: '520px' }}>
            <h2 style={{ margin: '0 0 0.5rem', fontSize: '1.25rem' }}>Invite Enterprise User</h2>
            <p style={{ margin: '0 0 1rem', color: 'var(--color-text-secondary)', fontSize: '0.85rem' }}>
              Issue a tokenized enterprise onboarding invitation with RBAC authorization (FR-ORG-003, 004).
            </p>

            {inviteResult ? (
              <div>
                <div className="alert alert-success" style={{ background: '#dcfce7', color: '#166534', padding: '1rem', borderRadius: '4px', marginBottom: '1rem' }}>
                  <strong>User Invitation Created!</strong>
                  <p style={{ margin: '0.5rem 0 0', fontSize: '0.85rem' }}>
                    Share this activation link with the team member:
                  </p>
                  <input
                    type="text"
                    readOnly
                    value={inviteResult.link}
                    style={{ width: '100%', marginTop: '0.5rem', padding: '0.5rem', fontFamily: 'monospace', fontSize: '0.8rem', border: '1px solid #86efac', borderRadius: '4px' }}
                    onClick={(e) => (e.target as HTMLInputElement).select()}
                  />
                </div>
                <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                  <button className="btn btn-primary" onClick={() => { setShowInviteModal(false); setInviteResult(null); }}>
                    Done
                  </button>
                </div>
              </div>
            ) : (
              <form onSubmit={handleInviteUser}>
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', marginBottom: '1rem' }}>
                  <div>
                    <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>First Name *</label>
                    <input
                      type="text"
                      required
                      value={newInvite.firstName}
                      onChange={(e) => setNewInvite({ ...newInvite, firstName: e.target.value })}
                      style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                    />
                  </div>
                  <div>
                    <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Last Name *</label>
                    <input
                      type="text"
                      required
                      value={newInvite.lastName}
                      onChange={(e) => setNewInvite({ ...newInvite, lastName: e.target.value })}
                      style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                    />
                  </div>
                </div>

                <div style={{ marginBottom: '1rem' }}>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Corporate Email *</label>
                  <input
                    type="email"
                    required
                    value={newInvite.email}
                    onChange={(e) => setNewInvite({ ...newInvite, email: e.target.value })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  />
                </div>

                <div style={{ marginBottom: '1rem' }}>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Department Scope</label>
                  <select
                    value={newInvite.departmentId}
                    onChange={(e) => setNewInvite({ ...newInvite, departmentId: e.target.value })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  >
                    <option value="">No Specific Department</option>
                    {departments.map((d) => (
                      <option key={d.id} value={d.id}>{d.name} ({d.code})</option>
                    ))}
                  </select>
                </div>

                <div style={{ marginBottom: '1.5rem' }}>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Assigned Roles (Select up to 3) *
                  </label>
                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '0.5rem' }}>
                    {PERMANENT_ROLES.map((r) => (
                      <label key={r.value} style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontSize: '0.85rem', cursor: 'pointer' }}>
                        <input
                          type="checkbox"
                          checked={newInvite.roles.includes(r.value)}
                          onChange={() => toggleInviteRole(r.value)}
                        />
                        {r.label}
                      </label>
                    ))}
                  </div>
                </div>

                <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                  <button type="button" className="btn btn-outline" onClick={() => setShowInviteModal(false)} disabled={submitting}>
                    Cancel
                  </button>
                  <button type="submit" className="btn btn-primary" disabled={submitting}>
                    {submitting ? 'Sending...' : 'Send Invitation'}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}

      {/* Modal: Create Department */}
      {showDeptModal && (
        <div className="modal-backdrop" style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1000 }}>
          <div className="modal-card" style={{ background: 'var(--color-surface)', borderRadius: '8px', padding: '1.5rem', width: '100%', maxWidth: '420px' }}>
            <h2 style={{ margin: '0 0 1rem', fontSize: '1.25rem' }}>Add Department</h2>
            <form onSubmit={handleCreateDept}>
              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Dept Code *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., ENG, MKT, OPS"
                  value={newDept.code}
                  onChange={(e) => setNewDept({ ...newDept, code: e.target.value.toUpperCase() })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'monospace' }}
                />
              </div>
              <div style={{ marginBottom: '1.5rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Department Name *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., Engineering & Infrastructure"
                  value={newDept.name}
                  onChange={(e) => setNewDept({ ...newDept, name: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                <button type="button" className="btn btn-outline" onClick={() => setShowDeptModal(false)} disabled={submitting}>
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={submitting}>
                  {submitting ? 'Saving...' : 'Save Department'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal: Create Location */}
      {showLocModal && (
        <div className="modal-backdrop" style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1000 }}>
          <div className="modal-card" style={{ background: 'var(--color-surface)', borderRadius: '8px', padding: '1.5rem', width: '100%', maxWidth: '420px' }}>
            <h2 style={{ margin: '0 0 1rem', fontSize: '1.25rem' }}>Add Operating Location</h2>
            <form onSubmit={handleCreateLoc}>
              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Location Code *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., HQ-SFO, DC-ASH"
                  value={newLoc.code}
                  onChange={(e) => setNewLoc({ ...newLoc, code: e.target.value.toUpperCase() })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'monospace' }}
                />
              </div>
              <div style={{ marginBottom: '1.5rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Facility / Location Name *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., San Francisco Global Headquarters"
                  value={newLoc.name}
                  onChange={(e) => setNewLoc({ ...newLoc, name: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                <button type="button" className="btn btn-outline" onClick={() => setShowLocModal(false)} disabled={submitting}>
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={submitting}>
                  {submitting ? 'Saving...' : 'Save Location'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal: Create Delegation */}
      {showDelegationModal && (
        <div className="modal-backdrop" style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1000 }}>
          <div className="modal-card" style={{ background: 'var(--color-surface)', borderRadius: '8px', padding: '1.5rem', width: '100%', maxWidth: '480px' }}>
            <h2 style={{ margin: '0 0 0.5rem', fontSize: '1.25rem' }}>Delegate Approval Authority</h2>
            <p style={{ margin: '0 0 1rem', color: 'var(--color-text-secondary)', fontSize: '0.85rem' }}>
              Assign temporary signing and approval authority to a qualified peer with full dual-audit logging (FR-ORG-005).
            </p>
            <form onSubmit={handleCreateDelegation}>
              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Designated Delegate *</label>
                <select
                  required
                  value={newDelegation.delegateUserId}
                  onChange={(e) => setNewDelegation({ ...newDelegation, delegateUserId: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                >
                  <option value="">Select Colleague</option>
                  {users.map((u) => (
                    <option key={u.id} value={u.id}>
                      {u.firstName} {u.lastName} ({u.email})
                    </option>
                  ))}
                </select>
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', marginBottom: '1rem' }}>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Start Date *</label>
                  <input
                    type="date"
                    required
                    value={newDelegation.startDate}
                    onChange={(e) => setNewDelegation({ ...newDelegation, startDate: e.target.value })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  />
                </div>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>End Date *</label>
                  <input
                    type="date"
                    required
                    value={newDelegation.endDate}
                    onChange={(e) => setNewDelegation({ ...newDelegation, endDate: e.target.value })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  />
                </div>
              </div>

              <div style={{ marginBottom: '1.5rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>Delegation Justification *</label>
                <textarea
                  required
                  rows={2}
                  placeholder="e.g., Annual leave coverage for corporate expenditures..."
                  value={newDelegation.reason}
                  onChange={(e) => setNewDelegation({ ...newDelegation, reason: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'inherit' }}
                />
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                <button type="button" className="btn btn-outline" onClick={() => setShowDelegationModal(false)} disabled={submitting}>
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={submitting}>
                  {submitting ? 'Registering...' : 'Confirm Delegation'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
