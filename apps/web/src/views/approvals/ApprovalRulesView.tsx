import React, { useEffect, useState } from 'react';
import { approvalApi } from '../../api/approvalApi';
import { organizationApi } from '../../api/organizationApi';
import { catalogApi } from '../../api/catalogApi';
import { ApprovalRule, Department, Category } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';

export const ApprovalRulesView: React.FC = () => {
  const [rules, setRules] = useState<ApprovalRule[]>([]);
  const [departments, setDepartments] = useState<Department[]>([]);
  const [categories, setCategories] = useState<Category[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const [showCreateModal, setShowCreateModal] = useState(false);
  const [creating, setCreating] = useState(false);

  const [newRule, setNewRule] = useState<{
    name: string;
    description: string;
    departmentId: string;
    categoryId: string;
    minAmount: number;
    maxAmount: string;
    stepOrder: number;
    approverRole: string;
    dueDays: number;
  }>({
    name: '',
    description: '',
    departmentId: '',
    categoryId: '',
    minAmount: 0,
    maxAmount: '',
    stepOrder: 1,
    approverRole: 'FINANCE_MANAGER',
    dueDays: 3,
  });

  const loadData = async () => {
    setLoading(true);
    setError(null);
    try {
      const [rulesData, deptData, catData] = await Promise.all([
        approvalApi.listRules(),
        organizationApi.listDepartments(),
        catalogApi.listCategories(),
      ]);
      setRules(rulesData);
      setDepartments(deptData);
      setCategories(catData);
    } catch (err: any) {
      setError(err.message || 'Failed to load approval rules matrix');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleToggleStatus = async (rule: ApprovalRule) => {
    const nextStatus = rule.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    try {
      await approvalApi.updateRuleStatus(rule.id, nextStatus);
      setSuccess(`Rule "${rule.name}" is now ${nextStatus}.`);
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to update rule status');
    }
  };

  const handleCreateRule = async (e: React.FormEvent) => {
    e.preventDefault();
    setCreating(true);
    setError(null);
    setSuccess(null);

    try {
      await approvalApi.createRule({
        name: newRule.name,
        description: newRule.description || undefined,
        departmentId: newRule.departmentId || undefined,
        categoryId: newRule.categoryId || undefined,
        minAmount: Number(newRule.minAmount),
        maxAmount: newRule.maxAmount ? Number(newRule.maxAmount) : undefined,
        stepOrder: Number(newRule.stepOrder),
        approverRole: newRule.approverRole,
        dueDays: Number(newRule.dueDays),
        status: 'ACTIVE',
      });
      setSuccess('Approval rule created successfully.');
      setShowCreateModal(false);
      setNewRule({
        name: '',
        description: '',
        departmentId: '',
        categoryId: '',
        minAmount: 0,
        maxAmount: '',
        stepOrder: 1,
        approverRole: 'FINANCE_MANAGER',
        dueDays: 3,
      });
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to create approval rule');
    } finally {
      setCreating(false);
    }
  };

  return (
    <div className="view-container">
      <div className="view-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.5rem' }}>
        <div>
          <h1 style={{ margin: 0, fontSize: '1.5rem', fontWeight: 600 }}>Approval Matrix & Routing Rules</h1>
          <p style={{ margin: '0.25rem 0 0', color: 'var(--color-text-secondary)', fontSize: '0.875rem' }}>
            Configure multi-tiered, threshold-based approval steps and governance constraints (FR-APR-001, FR-APR-003, FR-APR-004).
          </p>
        </div>
        <button
          className="btn btn-primary"
          onClick={() => setShowCreateModal(true)}
          id="btn-create-approval-rule"
        >
          + Add Approval Rule
        </button>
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

      {loading ? (
        <div style={{ textAlign: 'center', padding: '3rem', color: 'var(--color-text-secondary)' }}>
          Loading approval rules...
        </div>
      ) : rules.length === 0 ? (
        <div className="card" style={{ padding: '3rem', textAlign: 'center', background: 'var(--color-surface)' }}>
          <h3>No Approval Rules Configured</h3>
          <p style={{ color: 'var(--color-text-secondary)', maxWidth: '460px', margin: '0.5rem auto 1.5rem' }}>
            Define routing rules specifying approver roles, minimum thresholds, and department criteria to route requisitions automatically.
          </p>
          <button className="btn btn-primary" onClick={() => setShowCreateModal(true)}>
            Create First Rule
          </button>
        </div>
      ) : (
        <div className="card" style={{ overflowX: 'auto', background: 'var(--color-surface)', borderRadius: '6px', border: '1px solid var(--color-border)' }}>
          <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Step Order</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Rule Name</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Role / Authority</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Threshold Range</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Department</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>SLA (Days)</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Status</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)', textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {rules.map((rule) => {
                const dept = departments.find((d) => d.id === rule.departmentId);
                return (
                  <tr key={rule.id} style={{ borderBottom: '1px solid var(--color-border)' }}>
                    <td style={{ padding: '0.75rem 1rem', fontWeight: 600 }}>Step {rule.stepOrder}</td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      <div style={{ fontWeight: 500 }}>{rule.name}</div>
                      {rule.description && (
                        <div style={{ fontSize: '0.75rem', color: 'var(--color-text-secondary)' }}>{rule.description}</div>
                      )}
                    </td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      <span className="badge badge-secondary" style={{ padding: '0.2rem 0.5rem', borderRadius: '4px', background: 'var(--color-bg-secondary)', fontSize: '0.8rem' }}>
                        {rule.approverRole}
                      </span>
                    </td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      ${rule.minAmount.toLocaleString()} {rule.maxAmount ? `to $${rule.maxAmount.toLocaleString()}` : '+'}
                    </td>
                    <td style={{ padding: '0.75rem 1rem', color: 'var(--color-text-secondary)' }}>
                      {dept ? dept.name : 'All Departments'}
                    </td>
                    <td style={{ padding: '0.75rem 1rem' }}>{rule.dueDays}d</td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      <StatusBadge status={rule.status} />
                    </td>
                    <td style={{ padding: '0.75rem 1rem', textAlign: 'right' }}>
                      <button
                        className="btn btn-sm btn-outline"
                        onClick={() => handleToggleStatus(rule)}
                        style={{ fontSize: '0.75rem', padding: '0.25rem 0.5rem' }}
                      >
                        {rule.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {/* Modal: Create Approval Rule */}
      {showCreateModal && (
        <div
          className="modal-backdrop"
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(0,0,0,0.5)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 1000,
          }}
        >
          <div
            className="modal-card"
            style={{
              background: 'var(--color-surface)',
              borderRadius: '8px',
              padding: '1.5rem',
              width: '100%',
              maxWidth: '560px',
              boxShadow: '0 20px 25px -5px rgba(0,0,0,0.1)',
            }}
          >
            <h2 style={{ margin: '0 0 1rem', fontSize: '1.25rem' }}>Create Approval Rule</h2>
            <form onSubmit={handleCreateRule}>
              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Rule Name *
                </label>
                <input
                  type="text"
                  required
                  placeholder="e.g., Executive Budgetary Sign-off"
                  value={newRule.name}
                  onChange={(e) => setNewRule({ ...newRule, name: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                />
              </div>

              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Description
                </label>
                <input
                  type="text"
                  placeholder="Applies to expenditures exceeding capital allocation..."
                  value={newRule.description}
                  onChange={(e) => setNewRule({ ...newRule, description: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                />
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', marginBottom: '1rem' }}>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Approver Authority Role *
                  </label>
                  <select
                    value={newRule.approverRole}
                    onChange={(e) => setNewRule({ ...newRule, approverRole: e.target.value })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  >
                    <option value="DEPARTMENT_HEAD">Department Head</option>
                    <option value="FINANCE_MANAGER">Finance Manager</option>
                    <option value="PROCUREMENT_ADMIN">Procurement Admin</option>
                    <option value="VP_FINANCE">VP Finance / Executive</option>
                  </select>
                </div>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Sequence Step Order *
                  </label>
                  <input
                    type="number"
                    min="1"
                    required
                    value={newRule.stepOrder}
                    onChange={(e) => setNewRule({ ...newRule, stepOrder: Number(e.target.value) })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  />
                </div>
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', marginBottom: '1rem' }}>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Minimum Amount ($) *
                  </label>
                  <input
                    type="number"
                    min="0"
                    step="0.01"
                    required
                    value={newRule.minAmount}
                    onChange={(e) => setNewRule({ ...newRule, minAmount: Number(e.target.value) })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  />
                </div>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Maximum Amount ($) (Optional)
                  </label>
                  <input
                    type="number"
                    min="0"
                    step="0.01"
                    placeholder="Unlimited"
                    value={newRule.maxAmount}
                    onChange={(e) => setNewRule({ ...newRule, maxAmount: e.target.value })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  />
                </div>
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: '1rem', marginBottom: '1.5rem' }}>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Department Scope
                  </label>
                  <select
                    value={newRule.departmentId}
                    onChange={(e) => setNewRule({ ...newRule, departmentId: e.target.value })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  >
                    <option value="">All Departments</option>
                    {departments.map((d) => (
                      <option key={d.id} value={d.id}>
                        {d.name} ({d.code})
                      </option>
                    ))}
                  </select>
                </div>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Category Scope
                  </label>
                  <select
                    value={newRule.categoryId}
                    onChange={(e) => setNewRule({ ...newRule, categoryId: e.target.value })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  >
                    <option value="">All Categories</option>
                    {categories.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.name} ({c.code})
                      </option>
                    ))}
                  </select>
                </div>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                    Turnaround SLA (Days) *
                  </label>
                  <input
                    type="number"
                    min="1"
                    max="30"
                    required
                    value={newRule.dueDays}
                    onChange={(e) => setNewRule({ ...newRule, dueDays: Number(e.target.value) })}
                    style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                  />
                </div>
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                <button
                  type="button"
                  className="btn btn-outline"
                  onClick={() => setShowCreateModal(false)}
                  disabled={creating}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={creating}
                  id="btn-submit-rule"
                >
                  {creating ? 'Saving...' : 'Save Rule'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
