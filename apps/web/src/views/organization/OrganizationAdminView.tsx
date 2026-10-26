import React, { useEffect, useState } from 'react';
import { organizationApi } from '../../api/organizationApi';
import { Department, Location, User, Delegation } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ControlStrip } from '../../components/layout/ControlStrip';
import { PERMANENT_ROLES, getPrimaryRoleLabel } from '../../utils/roles';
import {
  Users,
  Building2,
  MapPin,
  UserCheck,
  UserPlus,
  Plus,
  AlertCircle,
  CheckCircle2,
  ShieldCheck,
  KeyRound,
} from 'lucide-react';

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
      <ControlStrip
        breadcrumbs={['ProcureX', 'Administration', 'Organization & Access']}
        title="Organization & Access Governance"
        actions={
          activeTab === 'USERS' ? (
            <button
              className="btn-px btn-px-primary"
              onClick={() => {
                setInviteResult(null);
                setShowInviteModal(true);
              }}
              id="btn-invite-user"
            >
              <UserPlus size={16} /> Invite team member
            </button>
          ) : activeTab === 'DEPARTMENTS' ? (
            <button className="btn-px btn-px-primary" onClick={() => setShowDeptModal(true)}>
              <Plus size={16} /> Add department
            </button>
          ) : activeTab === 'LOCATIONS' ? (
            <button className="btn-px btn-px-primary" onClick={() => setShowLocModal(true)}>
              <Plus size={16} /> Add operating location
            </button>
          ) : (
            <button className="btn-px btn-px-primary" onClick={() => setShowDelegationModal(true)}>
              <UserCheck size={16} /> Delegate approval authority
            </button>
          )
        }
      />

      {error && (
        <div className="alert-px alert-px-danger mb-4" role="alert">
          <AlertCircle size={18} className="me-2 text-danger flex-shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {success && (
        <div className="alert-px alert-px-success mb-4" role="status">
          <CheckCircle2 size={18} className="me-2 text-success flex-shrink-0" />
          <span>{success}</span>
        </div>
      )}

      {/* Tabs */}
      <div className="d-flex align-items-center gap-2 mb-4">
        <button
          className={`btn-px btn-px-sm ${activeTab === 'USERS' ? 'btn-px-primary' : 'btn-px-ghost'}`}
          onClick={() => setActiveTab('USERS')}
        >
          <Users size={14} className="me-1" />
          User directory ({users.length})
        </button>
        <button
          className={`btn-px btn-px-sm ${activeTab === 'DEPARTMENTS' ? 'btn-px-primary' : 'btn-px-ghost'}`}
          onClick={() => setActiveTab('DEPARTMENTS')}
        >
          <Building2 size={14} className="me-1" />
          Departments ({departments.length})
        </button>
        <button
          className={`btn-px btn-px-sm ${activeTab === 'LOCATIONS' ? 'btn-px-primary' : 'btn-px-ghost'}`}
          onClick={() => setActiveTab('LOCATIONS')}
        >
          <MapPin size={14} className="me-1" />
          Operating locations ({locations.length})
        </button>
        <button
          className={`btn-px btn-px-sm ${activeTab === 'DELEGATIONS' ? 'btn-px-primary' : 'btn-px-ghost'}`}
          onClick={() => setActiveTab('DELEGATIONS')}
        >
          <UserCheck size={14} className="me-1" />
          Authority delegations ({delegations.length})
        </button>
      </div>

      {loading ? (
        <div className="surface-card p-5 text-center text-muted">
          Loading organizational governance master...
        </div>
      ) : activeTab === 'USERS' ? (
        /* Users Table */
        <div className="table-enterprise-container">
          <div className="table-scroll">
            <table className="table-enterprise">
              <thead>
                <tr>
                  <th>Full name</th>
                  <th>Email address</th>
                  <th>Primary role</th>
                  <th>Department</th>
                  <th>MFA status</th>
                  <th style={{ width: '130px' }}>Status</th>
                </tr>
              </thead>
              <tbody>
                {users.map((u) => {
                  const dept = departments.find((d) => d.id === u.departmentId);
                  return (
                    <tr key={u.id}>
                      <td>
                        <span className="fw-semibold text-dark">
                          {u.firstName} {u.lastName}
                        </span>
                      </td>
                      <td>
                        <span className="font-monospace small text-muted">{u.email}</span>
                      </td>
                      <td>
                        <span className="badge-px badge-px-neutral">
                          {getPrimaryRoleLabel(u.roles)}
                        </span>
                      </td>
                      <td className="text-muted">
                        {dept ? dept.name : '—'}
                      </td>
                      <td>
                        {u.mfaEnabled ? (
                          <span className="badge-px badge-px-success d-inline-flex align-items-center gap-1">
                            <KeyRound size={12} /> TOTP active
                          </span>
                        ) : (
                          <span className="text-muted small">Not configured</span>
                        )}
                      </td>
                      <td>
                        <StatusBadge status={u.status} />
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      ) : activeTab === 'DEPARTMENTS' ? (
        /* Departments Table */
        <div className="table-enterprise-container">
          <div className="table-scroll">
            <table className="table-enterprise">
              <thead>
                <tr>
                  <th style={{ width: '140px' }}>Dept code</th>
                  <th>Department name</th>
                  <th style={{ width: '130px' }}>Status</th>
                </tr>
              </thead>
              <tbody>
                {departments.map((d) => (
                  <tr key={d.id}>
                    <td>
                      <span className="font-monospace fw-semibold px-2 py-0.5 rounded bg-surface-subtle border">
                        {d.code}
                      </span>
                    </td>
                    <td className="fw-medium text-dark">{d.name}</td>
                    <td>
                      <StatusBadge status={d.status} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      ) : activeTab === 'LOCATIONS' ? (
        /* Locations Table */
        <div className="table-enterprise-container">
          <div className="table-scroll">
            <table className="table-enterprise">
              <thead>
                <tr>
                  <th style={{ width: '140px' }}>Location code</th>
                  <th>Facility / site name</th>
                  <th style={{ width: '130px' }}>Status</th>
                </tr>
              </thead>
              <tbody>
                {locations.map((l) => (
                  <tr key={l.id}>
                    <td>
                      <span className="font-monospace fw-semibold px-2 py-0.5 rounded bg-surface-subtle border">
                        {l.code}
                      </span>
                    </td>
                    <td className="fw-medium text-dark">{l.name}</td>
                    <td>
                      <StatusBadge status={l.status} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      ) : (
        /* Delegations Table */
        <div>
          <div className="alert-px alert-px-info mb-3 d-flex align-items-start gap-2">
            <ShieldCheck size={18} className="mt-0.5 flex-shrink-0 text-primary" />
            <div>
              <strong>Dual-actor audit principle (FR-ORG-005):</strong> When a delegate acts on an approval, the system records both the acting delegate and the delegator user in the immutable audit trail.
            </div>
          </div>

          <div className="table-enterprise-container">
            <div className="table-scroll">
              <table className="table-enterprise">
                <thead>
                  <tr>
                    <th>Delegator</th>
                    <th>Acting delegate</th>
                    <th>Delegated roles</th>
                    <th>Effective period</th>
                    <th>Justification</th>
                    <th style={{ width: '120px' }}>Status</th>
                    <th style={{ width: '120px', textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {delegations.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="text-center py-4 text-muted">
                        No active or historical authority delegations.
                      </td>
                    </tr>
                  ) : (
                    delegations.map((del) => (
                      <tr key={del.id}>
                        <td className="fw-semibold text-dark">
                          {del.delegatorName || del.delegatorUserId}
                        </td>
                        <td>{del.delegateName || del.delegateUserId}</td>
                        <td>
                          <span className="font-monospace small">
                            {del.delegatedRoles?.join(', ')}
                          </span>
                        </td>
                        <td className="small text-muted">
                          {del.startDate} to {del.endDate}
                        </td>
                        <td className="small text-muted">{del.reason}</td>
                        <td>
                          <StatusBadge status={del.status} />
                        </td>
                        <td style={{ textAlign: 'right' }}>
                          {del.status === 'ACTIVE' && (
                            <button
                              className="btn-px btn-px-sm btn-px-ghost text-danger"
                              onClick={() => handleRevokeDelegation(del.id)}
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
        </div>
      )}

      {/* Modal: Invite User */}
      {showInviteModal && (
        <div className="modal-backdrop-px">
          <div className="modal-card-px" style={{ maxWidth: '520px' }}>
            <div className="modal-header-px mb-3">
              <h3 className="modal-title-px">Invite enterprise team member</h3>
              <p className="text-muted small mb-0">
                Issue a tokenized enterprise onboarding invitation with role-based authorization.
              </p>
            </div>

            {inviteResult ? (
              <div>
                <div className="alert-px alert-px-success mb-3">
                  <strong>User invitation created!</strong>
                  <p className="small mb-2 mt-1">
                    Share this activation link with the team member:
                  </p>
                  <input
                    type="text"
                    readOnly
                    value={inviteResult.link}
                    className="form-control-px font-monospace small"
                    onClick={(e) => (e.target as HTMLInputElement).select()}
                  />
                </div>
                <div className="d-flex justify-content-end">
                  <button
                    className="btn-px btn-px-primary"
                    onClick={() => {
                      setShowInviteModal(false);
                      setInviteResult(null);
                    }}
                  >
                    Done
                  </button>
                </div>
              </div>
            ) : (
              <form onSubmit={handleInviteUser}>
                <div className="row g-3 mb-3">
                  <div className="col-6">
                    <label className="form-label-px">First name *</label>
                    <input
                      type="text"
                      required
                      value={newInvite.firstName}
                      onChange={(e) => setNewInvite({ ...newInvite, firstName: e.target.value })}
                      className="form-control-px"
                    />
                  </div>
                  <div className="col-6">
                    <label className="form-label-px">Last name *</label>
                    <input
                      type="text"
                      required
                      value={newInvite.lastName}
                      onChange={(e) => setNewInvite({ ...newInvite, lastName: e.target.value })}
                      className="form-control-px"
                    />
                  </div>
                </div>

                <div className="mb-3">
                  <label className="form-label-px">Corporate email *</label>
                  <input
                    type="email"
                    required
                    value={newInvite.email}
                    onChange={(e) => setNewInvite({ ...newInvite, email: e.target.value })}
                    className="form-control-px"
                  />
                </div>

                <div className="mb-3">
                  <label className="form-label-px">Department scope</label>
                  <select
                    value={newInvite.departmentId}
                    onChange={(e) => setNewInvite({ ...newInvite, departmentId: e.target.value })}
                    className="form-control-px"
                  >
                    <option value="">No specific department</option>
                    {departments.map((d) => (
                      <option key={d.id} value={d.id}>
                        {d.name} ({d.code})
                      </option>
                    ))}
                  </select>
                </div>

                <div className="mb-4">
                  <label className="form-label-px">Assigned roles (select up to 3) *</label>
                  <div className="row g-2">
                    {PERMANENT_ROLES.map((r) => (
                      <div key={r.value} className="col-6">
                        <label className="d-flex align-items-center gap-2 p-2 rounded bg-surface-subtle border mb-0" style={{ cursor: 'pointer' }}>
                          <input
                            type="checkbox"
                            checked={newInvite.roles.includes(r.value)}
                            onChange={() => toggleInviteRole(r.value)}
                          />
                          <span className="small fw-medium">{r.label}</span>
                        </label>
                      </div>
                    ))}
                  </div>
                </div>

                <div className="d-flex justify-content-end gap-2">
                  <button
                    type="button"
                    className="btn-px btn-px-ghost"
                    onClick={() => setShowInviteModal(false)}
                    disabled={submitting}
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    className="btn-px btn-px-primary"
                    disabled={submitting}
                  >
                    {submitting ? 'Sending...' : 'Send invitation'}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}

      {/* Modal: Create Department */}
      {showDeptModal && (
        <div className="modal-backdrop-px">
          <div className="modal-card-px" style={{ maxWidth: '440px' }}>
            <div className="modal-header-px mb-3">
              <h3 className="modal-title-px">Add department</h3>
              <p className="text-muted small mb-0">Create an organizational cost and operational department.</p>
            </div>
            <form onSubmit={handleCreateDept}>
              <div className="mb-3">
                <label className="form-label-px">Dept code *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., ENG, MKT, OPS"
                  value={newDept.code}
                  onChange={(e) => setNewDept({ ...newDept, code: e.target.value.toUpperCase() })}
                  className="form-control-px font-monospace"
                />
              </div>
              <div className="mb-4">
                <label className="form-label-px">Department name *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., Engineering & Infrastructure"
                  value={newDept.name}
                  onChange={(e) => setNewDept({ ...newDept, name: e.target.value })}
                  className="form-control-px"
                />
              </div>
              <div className="d-flex justify-content-end gap-2">
                <button
                  type="button"
                  className="btn-px btn-px-ghost"
                  onClick={() => setShowDeptModal(false)}
                  disabled={submitting}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn-px btn-px-primary"
                  disabled={submitting}
                >
                  {submitting ? 'Saving...' : 'Save department'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal: Create Location */}
      {showLocModal && (
        <div className="modal-backdrop-px">
          <div className="modal-card-px" style={{ maxWidth: '440px' }}>
            <div className="modal-header-px mb-3">
              <h3 className="modal-title-px">Add operating location</h3>
              <p className="text-muted small mb-0">Register a facility or delivery address location.</p>
            </div>
            <form onSubmit={handleCreateLoc}>
              <div className="mb-3">
                <label className="form-label-px">Location code *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., HQ-SFO, DC-ASH"
                  value={newLoc.code}
                  onChange={(e) => setNewLoc({ ...newLoc, code: e.target.value.toUpperCase() })}
                  className="form-control-px font-monospace"
                />
              </div>
              <div className="mb-4">
                <label className="form-label-px">Facility / location name *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., San Francisco Global Headquarters"
                  value={newLoc.name}
                  onChange={(e) => setNewLoc({ ...newLoc, name: e.target.value })}
                  className="form-control-px"
                />
              </div>
              <div className="d-flex justify-content-end gap-2">
                <button
                  type="button"
                  className="btn-px btn-px-ghost"
                  onClick={() => setShowLocModal(false)}
                  disabled={submitting}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn-px btn-px-primary"
                  disabled={submitting}
                >
                  {submitting ? 'Saving...' : 'Save location'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal: Create Delegation */}
      {showDelegationModal && (
        <div className="modal-backdrop-px">
          <div className="modal-card-px" style={{ maxWidth: '480px' }}>
            <div className="modal-header-px mb-3">
              <h3 className="modal-title-px">Delegate approval authority</h3>
              <p className="text-muted small mb-0">
                Assign temporary signing and approval authority to a qualified peer with full dual-audit logging.
              </p>
            </div>
            <form onSubmit={handleCreateDelegation}>
              <div className="mb-3">
                <label className="form-label-px">Designated delegate *</label>
                <select
                  required
                  value={newDelegation.delegateUserId}
                  onChange={(e) => setNewDelegation({ ...newDelegation, delegateUserId: e.target.value })}
                  className="form-control-px"
                >
                  <option value="">Select Colleague</option>
                  {users.map((u) => (
                    <option key={u.id} value={u.id}>
                      {u.firstName} {u.lastName} ({u.email})
                    </option>
                  ))}
                </select>
              </div>

              <div className="row g-3 mb-3">
                <div className="col-6">
                  <label className="form-label-px">Start date *</label>
                  <input
                    type="date"
                    required
                    value={newDelegation.startDate}
                    onChange={(e) => setNewDelegation({ ...newDelegation, startDate: e.target.value })}
                    className="form-control-px"
                  />
                </div>
                <div className="col-6">
                  <label className="form-label-px">End date *</label>
                  <input
                    type="date"
                    required
                    value={newDelegation.endDate}
                    onChange={(e) => setNewDelegation({ ...newDelegation, endDate: e.target.value })}
                    className="form-control-px"
                  />
                </div>
              </div>

              <div className="mb-4">
                <label className="form-label-px">Delegation justification *</label>
                <textarea
                  required
                  rows={2}
                  placeholder="e.g., Annual leave coverage for corporate expenditures..."
                  value={newDelegation.reason}
                  onChange={(e) => setNewDelegation({ ...newDelegation, reason: e.target.value })}
                  className="form-control-px"
                />
              </div>

              <div className="d-flex justify-content-end gap-2">
                <button
                  type="button"
                  className="btn-px btn-px-ghost"
                  onClick={() => setShowDelegationModal(false)}
                  disabled={submitting}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn-px btn-px-primary"
                  disabled={submitting}
                >
                  {submitting ? 'Registering...' : 'Confirm delegation'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
