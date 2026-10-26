import React, { useEffect, useState } from 'react';
import { catalogApi } from '../../api/catalogApi';
import { Category, UnitOfMeasure } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ControlStrip } from '../../components/layout/ControlStrip';
import { Plus, Layers, Scale, AlertCircle, CheckCircle2, ShieldCheck } from 'lucide-react';

export const CatalogView: React.FC = () => {
  const [activeTab, setActiveTab] = useState<'CATEGORIES' | 'UOM'>('CATEGORIES');

  const [categories, setCategories] = useState<Category[]>([]);
  const [uoms, setUoms] = useState<UnitOfMeasure[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  // Category Modal
  const [showCategoryModal, setShowCategoryModal] = useState(false);
  const [savingCategory, setSavingCategory] = useState(false);
  const [newCat, setNewCat] = useState({
    code: '',
    name: '',
    description: '',
    parentId: '',
  });

  // UOM Modal
  const [showUomModal, setShowUomModal] = useState(false);
  const [savingUom, setSavingUom] = useState(false);
  const [newUom, setNewUom] = useState({
    code: '',
    name: '',
    description: '',
    allowFractions: false,
  });

  const loadData = async () => {
    setLoading(true);
    setError(null);
    try {
      const [cats, uomList] = await Promise.all([
        catalogApi.listCategories(),
        catalogApi.listUnitsOfMeasure(),
      ]);
      setCategories(cats);
      setUoms(uomList);
    } catch (err: any) {
      setError(err.message || 'Failed to load catalog reference data');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleToggleCategoryStatus = async (cat: Category) => {
    const nextStatus = cat.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    try {
      await catalogApi.updateCategoryStatus(cat.id, nextStatus);
      setSuccess(`Category "${cat.name}" is now ${nextStatus}. Existing historical records preserved.`);
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to update category status');
    }
  };

  const handleCreateCategory = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingCategory(true);
    setError(null);
    try {
      await catalogApi.createCategory({
        code: newCat.code,
        name: newCat.name,
        description: newCat.description || undefined,
        parentId: newCat.parentId || null,
      });
      setSuccess(`Category "${newCat.name}" created successfully.`);
      setShowCategoryModal(false);
      setNewCat({ code: '', name: '', description: '', parentId: '' });
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to create category');
    } finally {
      setSavingCategory(false);
    }
  };

  const handleCreateUom = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingUom(true);
    setError(null);
    try {
      await catalogApi.createUnitOfMeasure({
        code: newUom.code,
        name: newUom.name,
        description: newUom.description || undefined,
        allowFractions: newUom.allowFractions,
      });
      setSuccess(`Unit of Measure "${newUom.name}" (${newUom.code}) created successfully.`);
      setShowUomModal(false);
      setNewUom({ code: '', name: '', description: '', allowFractions: false });
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to create Unit of Measure');
    } finally {
      setSavingUom(false);
    }
  };

  return (
    <div className="view-container">
      <ControlStrip
        breadcrumbs={['ProcureX', 'Catalog', 'Taxonomy & Units']}
        title="Catalog Taxonomy & Units"
        actions={
          activeTab === 'CATEGORIES' ? (
            <button
              className="btn-px btn-px-primary"
              onClick={() => setShowCategoryModal(true)}
              id="btn-add-category"
            >
              <Plus size={16} /> Add spend category
            </button>
          ) : (
            <button
              className="btn-px btn-px-primary"
              onClick={() => setShowUomModal(true)}
              id="btn-add-uom"
            >
              <Plus size={16} /> Add unit of measure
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

      {/* Tab Pills */}
      <div className="d-flex align-items-center gap-2 mb-4">
        <button
          className={`btn-px btn-px-sm ${activeTab === 'CATEGORIES' ? 'btn-px-primary' : 'btn-px-ghost'}`}
          onClick={() => setActiveTab('CATEGORIES')}
        >
          <Layers size={14} className="me-1" />
          Hierarchical categories ({categories.length})
        </button>
        <button
          className={`btn-px btn-px-sm ${activeTab === 'UOM' ? 'btn-px-primary' : 'btn-px-ghost'}`}
          onClick={() => setActiveTab('UOM')}
        >
          <Scale size={14} className="me-1" />
          Units of measure ({uoms.length})
        </button>
      </div>

      {loading ? (
        <div className="surface-card p-5 text-center text-muted">
          Loading catalog reference master...
        </div>
      ) : activeTab === 'CATEGORIES' ? (
        /* Categories Table */
        <div className="table-enterprise-container">
          <div className="table-scroll">
            <table className="table-enterprise">
              <thead>
                <tr>
                  <th style={{ width: '140px' }}>Code</th>
                  <th>Category name</th>
                  <th>Taxonomy path</th>
                  <th style={{ width: '130px' }}>Status</th>
                  <th style={{ width: '140px', textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {categories.length === 0 ? (
                  <tr>
                    <td colSpan={5} className="text-center py-4 text-muted">
                      No categories registered yet.
                    </td>
                  </tr>
                ) : (
                  categories.map((cat) => (
                    <tr key={cat.id}>
                      <td>
                        <span className="font-monospace fw-semibold px-2 py-0.5 rounded bg-surface-subtle border">
                          {cat.code}
                        </span>
                      </td>
                      <td>
                        <div className="fw-medium text-dark">{cat.name}</div>
                        {cat.description && (
                          <div className="small text-muted">{cat.description}</div>
                        )}
                      </td>
                      <td>
                        <span className="font-monospace small text-muted">
                          {cat.path || `/${cat.code}`}
                        </span>
                      </td>
                      <td>
                        <StatusBadge status={cat.status} />
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <button
                          className="btn-px btn-px-sm btn-px-secondary"
                          onClick={() => handleToggleCategoryStatus(cat)}
                        >
                          {cat.status === 'ACTIVE' ? 'Soft deactivate' : 'Activate'}
                        </button>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      ) : (
        /* UOM Table */
        <div>
          <div className="alert-px alert-px-info mb-3 d-flex align-items-start gap-2">
            <ShieldCheck size={18} className="mt-0.5 flex-shrink-0 text-primary" />
            <div>
              <strong>Quantity rule enforcement (FR-CAT-003):</strong> Discrete units (e.g., Each, Piece) strictly reject decimal and fractional line quantities during requisition validation. Continuous units (e.g., Kilogram, Meter, Hour) permit fractional quantities.
            </div>
          </div>

          <div className="table-enterprise-container">
            <div className="table-scroll">
              <table className="table-enterprise">
                <thead>
                  <tr>
                    <th style={{ width: '140px' }}>Symbol / code</th>
                    <th>Unit name</th>
                    <th>Quantity precision</th>
                    <th style={{ width: '130px' }}>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {uoms.length === 0 ? (
                    <tr>
                      <td colSpan={4} className="text-center py-4 text-muted">
                        No units of measure registered yet.
                      </td>
                    </tr>
                  ) : (
                    uoms.map((uom) => (
                      <tr key={uom.id}>
                        <td>
                          <span className="font-monospace fw-semibold px-2 py-0.5 rounded bg-surface-subtle border">
                            {uom.code}
                          </span>
                        </td>
                        <td>
                          <div className="fw-medium text-dark">{uom.name}</div>
                          {uom.description && (
                            <div className="small text-muted">{uom.description}</div>
                          )}
                        </td>
                        <td>
                          {uom.allowFractions ? (
                            <span className="badge-px badge-px-success">
                              Fractions allowed (continuous)
                            </span>
                          ) : (
                            <span className="badge-px badge-px-neutral">
                              Whole numbers only (discrete)
                            </span>
                          )}
                        </td>
                        <td>
                          <StatusBadge status={uom.status} />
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

      {/* Modal: Add Category */}
      {showCategoryModal && (
        <div className="modal-backdrop-px">
          <div className="modal-card-px" style={{ maxWidth: '480px' }}>
            <div className="modal-header-px mb-3">
              <h3 className="modal-title-px">Add spend category</h3>
              <p className="text-muted small mb-0">Create a hierarchical procurement spend category.</p>
            </div>
            <form onSubmit={handleCreateCategory}>
              <div className="mb-3">
                <label className="form-label-px">Parent category (hierarchy)</label>
                <select
                  className="form-control-px"
                  value={newCat.parentId}
                  onChange={(e) => setNewCat({ ...newCat, parentId: e.target.value })}
                >
                  <option value="">Root category (top-level)</option>
                  {categories.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name} ({c.code})
                    </option>
                  ))}
                </select>
              </div>

              <div className="mb-3">
                <label className="form-label-px">Category code *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., IT-HW-SRV"
                  value={newCat.code}
                  onChange={(e) => setNewCat({ ...newCat, code: e.target.value.toUpperCase() })}
                  className="form-control-px font-monospace"
                />
              </div>

              <div className="mb-3">
                <label className="form-label-px">Category name *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., Enterprise Server Hardware"
                  value={newCat.name}
                  onChange={(e) => setNewCat({ ...newCat, name: e.target.value })}
                  className="form-control-px"
                />
              </div>

              <div className="mb-4">
                <label className="form-label-px">Description</label>
                <textarea
                  rows={2}
                  value={newCat.description}
                  onChange={(e) => setNewCat({ ...newCat, description: e.target.value })}
                  className="form-control-px"
                />
              </div>

              <div className="d-flex justify-content-end gap-2">
                <button
                  type="button"
                  className="btn-px btn-px-ghost"
                  onClick={() => setShowCategoryModal(false)}
                  disabled={savingCategory}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn-px btn-px-primary"
                  disabled={savingCategory}
                >
                  {savingCategory ? 'Saving...' : 'Save category'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal: Add Unit of Measure */}
      {showUomModal && (
        <div className="modal-backdrop-px">
          <div className="modal-card-px" style={{ maxWidth: '480px' }}>
            <div className="modal-header-px mb-3">
              <h3 className="modal-title-px">Add unit of measure</h3>
              <p className="text-muted small mb-0">Define mathematical measurement and quantity precision rules.</p>
            </div>
            <form onSubmit={handleCreateUom}>
              <div className="mb-3">
                <label className="form-label-px">Unit code / symbol *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., EA, KG, LTR, HR"
                  value={newUom.code}
                  onChange={(e) => setNewUom({ ...newUom, code: e.target.value.toUpperCase() })}
                  className="form-control-px font-monospace"
                />
              </div>

              <div className="mb-3">
                <label className="form-label-px">Unit display name *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g., Each, Kilogram, Consulting Hours"
                  value={newUom.name}
                  onChange={(e) => setNewUom({ ...newUom, name: e.target.value })}
                  className="form-control-px"
                />
              </div>

              <div className="mb-3">
                <label className="form-label-px">Description</label>
                <input
                  type="text"
                  value={newUom.description}
                  onChange={(e) => setNewUom({ ...newUom, description: e.target.value })}
                  className="form-control-px"
                />
              </div>

              <div className="mb-4 d-flex align-items-start gap-2 p-2 rounded bg-surface-subtle border">
                <input
                  type="checkbox"
                  id="chk-allow-fractions"
                  checked={newUom.allowFractions}
                  onChange={(e) => setNewUom({ ...newUom, allowFractions: e.target.checked })}
                  className="mt-1"
                />
                <label htmlFor="chk-allow-fractions" className="form-label-px mb-0" style={{ cursor: 'pointer' }}>
                  <div className="fw-semibold">Allow fractional / decimal quantities (FR-CAT-003)</div>
                  <div className="text-muted small">
                    Check for continuous goods (weight, volume, duration). Leave unchecked for discrete countable items.
                  </div>
                </label>
              </div>

              <div className="d-flex justify-content-end gap-2">
                <button
                  type="button"
                  className="btn-px btn-px-ghost"
                  onClick={() => setShowUomModal(false)}
                  disabled={savingUom}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn-px btn-px-primary"
                  disabled={savingUom}
                >
                  {savingUom ? 'Saving...' : 'Save unit of measure'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
