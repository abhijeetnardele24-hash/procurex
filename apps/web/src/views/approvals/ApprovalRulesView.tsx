import React, { useEffect, useState } from 'react';
import { approvalApi } from '../../api/approvalApi';
import { organizationApi } from '../../api/organizationApi';
import { catalogApi } from '../../api/catalogApi';
import { ApprovalRule, Department, Category } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ControlStrip } from '../../components/layout/ControlStrip';
import { formatRoleLabel } from '../../utils/roles';
import { Plus, Shield, CheckCircle, AlertTriangle } from 'lucide-react';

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
    approverRole: 'APPROVER',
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
        approverRole: 'APPROVER',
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
    <div>
      <ControlStrip
        title="Approval Matrix & Routing Rules"
        subtitle="Configure multi-tiered, threshold-based approval steps and governance constraints (FR-APR-001, FR-APR-003, FR-APR-004)"
        badge={
          <span
            className="badge px-2 py-1"
            style={{
              background: 'var(--px-pine-soft-bg, #E2EEE9)',
              color: 'var(--px-pine-primary, #195C4A)',
              border: '1px solid rgba(25, 92, 74, 0.2)',
            }}
          >
            {rules.length} Configured Rules
          </span>
        }
        breadcrumbs={[
          { label: 'ProcureX', href: '/' },
          { label: 'Approvals', href: '/approvals' },
          { label: 'Routing Matrix' },
        ]}
        actions={
          <button
            className="btn btn-sm btn-px btn-px-primary d-inline-flex align-items-center gap-1"
            onClick={() => setShowCreateModal(true)}
            id="btn-create-approval-rule"
            style={{ height: '34px' }}
          >
            <Plus size={14} /> Add Approval Rule
          </button>
        }
      />

      <div className="container-fluid px-4 pb-5">
        {error && (
          <div
            className="alert d-flex align-items-center gap-2 py-2 px-3 mb-4 small"
            role="alert"
            style={{
              background: 'var(--px-danger-bg, #F7E5E2)',
              color: 'var(--px-danger, #A83B35)',
              border: '1px solid rgba(168, 59, 53, 0.25)',
              borderRadius: '8px',
            }}
          >
            <AlertTriangle size={18} className="flex-shrink-0" />
            <div>{error}</div>
          </div>
        )}

        {success && (
          <div
            className="alert d-flex align-items-center gap-2 py-2 px-3 mb-4 small"
            role="alert"
            style={{
              background: 'var(--px-success-bg, #E4F2EA)',
              color: 'var(--px-success, #277A55)',
              border: '1px solid rgba(39, 122, 85, 0.25)',
              borderRadius: '8px',
            }}
          >
            <CheckCircle size={18} className="flex-shrink-0" />
            <div>{success}</div>
          </div>
        )}

        {loading ? (
          <div className="text-center py-5 text-secondary">
            <div className="spinner-border spinner-border-sm text-primary me-2" role="status" />
            Loading approval rules matrix...
          </div>
        ) : rules.length === 0 ? (
          <div className="card surface-card border-0 p-5 text-center" style={{ background: '#FBFAF7', borderRadius: '12px' }}>
            <Shield size={36} className="mx-auto mb-2 text-secondary" />
            <h3 className="h6 fw-bold text-dark mb-1">No Approval Rules Configured</h3>
            <p className="text-secondary small mb-3" style={{ maxWidth: '460px', margin: '0 auto' }}>
              Define routing rules specifying approver roles, minimum thresholds, and department criteria to route requisitions automatically.
            </p>
            <div>
              <button className="btn btn-sm btn-px btn-px-primary" onClick={() => setShowCreateModal(true)}>
                Create First Rule
              </button>
            </div>
          </div>
        ) : (
          <div className="table-enterprise-container mb-4">
            <div className="table-scroll">
              <table className="table-enterprise">
                <thead>
                  <tr>
                    <th scope="col" className="ps-4">Step sequence</th>
                    <th scope="col">Rule name</th>
                    <th scope="col">Authority role</th>
                    <th scope="col" className="col-num">Threshold range</th>
                    <th scope="col">Department scope</th>
                    <th scope="col">SLA (Days)</th>
                    <th scope="col">Status</th>
                    <th scope="col" className="col-num pe-4">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {rules.map((rule) => {
                    const dept = departments.find((d) => d.id === rule.departmentId);
                    return (
                      <tr key={rule.id}>
                        <td className="ps-4 font-monospace fw-semibold text-dark">Step {rule.stepOrder}</td>
                        <td>
                          <div className="fw-medium text-dark">{rule.name}</div>
                          {rule.description && (
                            <div className="text-secondary small" style={{ fontSize: '0.78rem' }}>{rule.description}</div>
                          )}
                        </td>
                        <td>
                          <span
                            className="badge"
                            style={{
                              background: 'var(--px-pine-soft-bg, #E2EEE9)',
                              color: 'var(--px-pine-primary, #195C4A)',
                              border: '1px solid rgba(25, 92, 74, 0.2)',
                              fontSize: '0.74rem',
                            }}
                          >
                            {formatRoleLabel(rule.approverRole)}
                          </span>
                        </td>
                        <td className="col-num num-currency" style={{ color: 'var(--px-ink-primary, #20231F)' }}>
                          ${rule.minAmount.toLocaleString()} {rule.maxAmount ? `to $${rule.maxAmount.toLocaleString()}` : '+'}
                        </td>
                        <td className="text-secondary">
                          {dept ? dept.name : 'All Departments'}
                        </td>
                        <td className="text-secondary font-monospace" style={{ fontSize: '0.8125rem' }}>{rule.dueDays}d</td>
                        <td>
                          <StatusBadge status={rule.status} />
                        </td>
                        <td className="col-num pe-4">
                          <button
                            className="btn btn-sm btn-px btn-px-secondary"
                            onClick={() => handleToggleStatus(rule)}
                            style={{ height: '28px', fontSize: '0.75rem', padding: '0 8px' }}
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
          </div>
        )}
      </div>

      {/* Modal: Create Approval Rule */}
      {showCreateModal && (
        <div
          className="modal show d-block"
          tabIndex={-1}
          style={{ backgroundColor: 'rgba(32, 35, 31, 0.45)', backdropFilter: 'blur(8px)', WebkitBackdropFilter: 'blur(8px)' }}
        >
          <div className="modal-dialog modal-dialog-centered">
            <div className="modal-content border-0 shadow-lg" style={{ borderRadius: '14px', background: '#FBFAF7', border: '1px solid var(--px-border, rgba(51, 55, 49, 0.16))' }}>
              <div className="modal-header border-bottom py-3 px-4">
                <h5 className="modal-title fw-bold" style={{ color: 'var(--px-ink-primary, #20231F)', fontSize: '1.1rem' }}>
                  Create Approval Rule
                </h5>
                <button type="button" className="btn-close" onClick={() => setShowCreateModal(false)} />
              </div>
              <form onSubmit={handleCreateRule}>
                <div className="modal-body p-4">
                  <div className="mb-3">
                    <label className="form-label-px">
                      Rule Name <span className="required-star">*</span>
                    </label>
                    <input
                      type="text"
                      required
                      placeholder="e.g. Budgetary Manager Review"
                      value={newRule.name}
                      onChange={(e) => setNewRule({ ...newRule, name: e.target.value })}
                      className="form-control-px"
                      style={{ background: '#FFFFFF' }}
                    />
                  </div>

                  <div className="mb-3">
                    <label className="form-label-px">Description</label>
                    <input
                      type="text"
                      placeholder="Applies to expenditures exceeding capital allocation..."
                      value={newRule.description}
                      onChange={(e) => setNewRule({ ...newRule, description: e.target.value })}
                      className="form-control-px"
                      style={{ background: '#FFFFFF' }}
                    />
                  </div>

                  <div className="row g-3 mb-3">
                    <div className="col-6">
                      <label className="form-label-px">
                        Authority Role <span className="required-star">*</span>
                      </label>
                      <select
                        value={newRule.approverRole}
                        onChange={(e) => setNewRule({ ...newRule, approverRole: e.target.value })}
                        className="form-control-px"
                        style={{ background: '#FFFFFF' }}
                      >
                        <option value="APPROVER">Approver</option>
                        <option value="PROCUREMENT_MANAGER">Procurement Manager</option>
                      </select>
                    </div>
                    <div className="col-6">
                      <label className="form-label-px">
                        Sequence Step Order <span className="required-star">*</span>
                      </label>
                      <input
                        type="number"
                        min="1"
                        required
                        value={newRule.stepOrder}
                        onChange={(e) => setNewRule({ ...newRule, stepOrder: Number(e.target.value) })}
                        className="form-control-px"
                        style={{ background: '#FFFFFF' }}
                      />
                    </div>
                  </div>

                  <div className="row g-3 mb-3">
                    <div className="col-6">
                      <label className="form-label-px">
                        Minimum Amount ($) <span className="required-star">*</span>
                      </label>
                      <input
                        type="number"
                        min="0"
                        step="0.01"
                        required
                        value={newRule.minAmount}
                        onChange={(e) => setNewRule({ ...newRule, minAmount: Number(e.target.value) })}
                        className="form-control-px"
                        style={{ background: '#FFFFFF' }}
                      />
                    </div>
                    <div className="col-6">
                      <label className="form-label-px">Maximum Amount ($)</label>
                      <input
                        type="number"
                        min="0"
                        step="0.01"
                        placeholder="Unlimited"
                        value={newRule.maxAmount}
                        onChange={(e) => setNewRule({ ...newRule, maxAmount: e.target.value })}
                        className="form-control-px"
                        style={{ background: '#FFFFFF' }}
                      />
                    </div>
                  </div>

                  <div className="row g-3 mb-2">
                    <div className="col-4">
                      <label className="form-label-px">Department</label>
                      <select
                        value={newRule.departmentId}
                        onChange={(e) => setNewRule({ ...newRule, departmentId: e.target.value })}
                        className="form-control-px"
                        style={{ background: '#FFFFFF', fontSize: '0.8125rem' }}
                      >
                        <option value="">All Depts</option>
                        {departments.map((d) => (
                          <option key={d.id} value={d.id}>
                            {d.name}
                          </option>
                        ))}
                      </select>
                    </div>
                    <div className="col-4">
                      <label className="form-label-px">Category</label>
                      <select
                        value={newRule.categoryId}
                        onChange={(e) => setNewRule({ ...newRule, categoryId: e.target.value })}
                        className="form-control-px"
                        style={{ background: '#FFFFFF', fontSize: '0.8125rem' }}
                      >
                        <option value="">All Categories</option>
                        {categories.map((c) => (
                          <option key={c.id} value={c.id}>
                            {c.name}
                          </option>
                        ))}
                      </select>
                    </div>
                    <div className="col-4">
                      <label className="form-label-px">
                        SLA (Days) <span className="required-star">*</span>
                      </label>
                      <input
                        type="number"
                        min="1"
                        max="30"
                        required
                        value={newRule.dueDays}
                        onChange={(e) => setNewRule({ ...newRule, dueDays: Number(e.target.value) })}
                        className="form-control-px"
                        style={{ background: '#FFFFFF' }}
                      />
                    </div>
                  </div>
                </div>

                <div className="modal-footer border-top py-3 px-4">
                  <button
                    type="button"
                    className="btn btn-sm btn-px btn-px-secondary"
                    onClick={() => setShowCreateModal(false)}
                    disabled={creating}
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    className="btn btn-sm btn-px btn-px-primary"
                    disabled={creating}
                    id="btn-submit-rule"
                  >
                    {creating ? 'Saving...' : 'Save Approval Rule'}
                  </button>
                </div>
              </form>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
