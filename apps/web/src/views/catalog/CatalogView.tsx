import React, { useEffect, useState } from 'react';
import { catalogApi } from '../../api/catalogApi';
import { Category, UnitOfMeasure } from '../../types';
import { StatusBadge } from '../../components/common/StatusBadge';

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
      <div className="view-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.5rem' }}>
        <div>
          <h1 style={{ margin: 0, fontSize: '1.5rem', fontWeight: 600 }}>Catalog Taxonomy & Units</h1>
          <p style={{ margin: '0.25rem 0 0', color: 'var(--color-text-secondary)', fontSize: '0.875rem' }}>
            Manage hierarchical spend categories and mathematical measurement units (FR-CAT-001..005).
          </p>
        </div>
        <div>
          {activeTab === 'CATEGORIES' ? (
            <button
              className="btn btn-primary"
              onClick={() => setShowCategoryModal(true)}
              id="btn-add-category"
            >
              + Add Spend Category
            </button>
          ) : (
            <button
              className="btn btn-primary"
              onClick={() => setShowUomModal(true)}
              id="btn-add-uom"
            >
              + Add Unit of Measure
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

      {/* Navigation Tabs */}
      <div style={{ display: 'flex', gap: '0.5rem', borderBottom: '1px solid var(--color-border)', marginBottom: '1.5rem' }}>
        <button
          onClick={() => setActiveTab('CATEGORIES')}
          style={{
            padding: '0.5rem 1rem',
            background: 'none',
            border: 'none',
            borderBottom: activeTab === 'CATEGORIES' ? '2px solid var(--color-primary)' : '2px solid transparent',
            color: activeTab === 'CATEGORIES' ? 'var(--color-primary)' : 'var(--color-text-secondary)',
            fontWeight: 600,
            cursor: 'pointer',
          }}
        >
          Hierarchical Categories ({categories.length})
        </button>
        <button
          onClick={() => setActiveTab('UOM')}
          style={{
            padding: '0.5rem 1rem',
            background: 'none',
            border: 'none',
            borderBottom: activeTab === 'UOM' ? '2px solid var(--color-primary)' : '2px solid transparent',
            color: activeTab === 'UOM' ? 'var(--color-primary)' : 'var(--color-text-secondary)',
            fontWeight: 600,
            cursor: 'pointer',
          }}
        >
          Units of Measure ({uoms.length})
        </button>
      </div>

      {loading ? (
        <div style={{ textAlign: 'center', padding: '3rem', color: 'var(--color-text-secondary)' }}>
          Loading catalog reference master...
        </div>
      ) : activeTab === 'CATEGORIES' ? (
        /* Categories Table */
        <div className="card" style={{ background: 'var(--color-surface)', borderRadius: '6px', border: '1px solid var(--color-border)', overflowX: 'auto' }}>
          <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Code</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Category Name</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Taxonomy Path</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Status</th>
                <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)', textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {categories.map((cat) => (
                <tr key={cat.id} style={{ borderBottom: '1px solid var(--color-border)' }}>
                  <td style={{ padding: '0.75rem 1rem', fontFamily: 'monospace', fontWeight: 600 }}>{cat.code}</td>
                  <td style={{ padding: '0.75rem 1rem' }}>
                    <div style={{ fontWeight: 500 }}>{cat.name}</div>
                    {cat.description && (
                      <div style={{ fontSize: '0.75rem', color: 'var(--color-text-secondary)' }}>{cat.description}</div>
                    )}
                  </td>
                  <td style={{ padding: '0.75rem 1rem', fontFamily: 'monospace', fontSize: '0.85rem', color: 'var(--color-text-secondary)' }}>
                    {cat.path || `/${cat.code}`}
                  </td>
                  <td style={{ padding: '0.75rem 1rem' }}>
                    <StatusBadge status={cat.status} />
                  </td>
                  <td style={{ padding: '0.75rem 1rem', textAlign: 'right' }}>
                    <button
                      className="btn btn-sm btn-outline"
                      onClick={() => handleToggleCategoryStatus(cat)}
                      style={{ fontSize: '0.75rem', padding: '0.2rem 0.5rem' }}
                    >
                      {cat.status === 'ACTIVE' ? 'Soft Deactivate' : 'Activate'}
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        /* UOM Table */
        <div>
          <div className="alert alert-info" style={{ background: '#eff6ff', color: '#1e40af', padding: '0.75rem 1rem', borderRadius: '4px', marginBottom: '1rem', border: '1px solid #bfdbfe' }}>
            <strong>Quantity Rule Enforcement (FR-CAT-003):</strong> Discrete units (e.g. Each, Piece) strictly reject decimal and fractional line quantities during requisition validation. Continuous units (e.g. Kilogram, Meter, Hour) permit fractional quantities.
          </div>
          <div className="card" style={{ background: 'var(--color-surface)', borderRadius: '6px', border: '1px solid var(--color-border)', overflowX: 'auto' }}>
            <table className="data-table" style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--color-border)', background: 'var(--color-bg-secondary)' }}>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Symbol / Code</th>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Unit Name</th>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Quantity Precision</th>
                  <th style={{ padding: '0.75rem 1rem', fontSize: '0.8rem', textTransform: 'uppercase', color: 'var(--color-text-secondary)' }}>Status</th>
                </tr>
              </thead>
              <tbody>
                {uoms.map((uom) => (
                  <tr key={uom.id} style={{ borderBottom: '1px solid var(--color-border)' }}>
                    <td style={{ padding: '0.75rem 1rem', fontFamily: 'monospace', fontWeight: 600 }}>{uom.code}</td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      <div style={{ fontWeight: 500 }}>{uom.name}</div>
                      {uom.description && (
                        <div style={{ fontSize: '0.75rem', color: 'var(--color-text-secondary)' }}>{uom.description}</div>
                      )}
                    </td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      {uom.allowFractions ? (
                        <span className="badge badge-success" style={{ background: '#dcfce7', color: '#166534', padding: '0.2rem 0.5rem', borderRadius: '4px', fontSize: '0.75rem' }}>
                          Fractions Allowed (Continuous)
                        </span>
                      ) : (
                        <span className="badge badge-secondary" style={{ background: '#f3f4f6', color: '#374151', padding: '0.2rem 0.5rem', borderRadius: '4px', fontSize: '0.75rem' }}>
                          Whole Numbers Only (Discrete)
                        </span>
                      )}
                    </td>
                    <td style={{ padding: '0.75rem 1rem' }}>
                      <StatusBadge status={uom.status} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Modal: Add Category */}
      {showCategoryModal && (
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
              maxWidth: '480px',
              boxShadow: '0 20px 25px -5px rgba(0,0,0,0.1)',
            }}
          >
            <h2 style={{ margin: '0 0 1rem', fontSize: '1.25rem' }}>Add Spend Category</h2>
            <form onSubmit={handleCreateCategory}>
              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Parent Category (Hierarchy)
                </label>
                <select
                  value={newCat.parentId}
                  onChange={(e) => setNewCat({ ...newCat, parentId: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                >
                  <option value="">Root Category (Top-Level)</option>
                  {categories.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name} ({c.code})
                    </option>
                  ))}
                </select>
              </div>

              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Category Code *
                </label>
                <input
                  type="text"
                  required
                  placeholder="e.g., IT-HW-SRV"
                  value={newCat.code}
                  onChange={(e) => setNewCat({ ...newCat, code: e.target.value.toUpperCase() })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'monospace' }}
                />
              </div>

              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Category Name *
                </label>
                <input
                  type="text"
                  required
                  placeholder="e.g., Enterprise Server Hardware"
                  value={newCat.name}
                  onChange={(e) => setNewCat({ ...newCat, name: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                />
              </div>

              <div style={{ marginBottom: '1.5rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Description
                </label>
                <textarea
                  rows={2}
                  value={newCat.description}
                  onChange={(e) => setNewCat({ ...newCat, description: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'inherit' }}
                />
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                <button
                  type="button"
                  className="btn btn-outline"
                  onClick={() => setShowCategoryModal(false)}
                  disabled={savingCategory}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={savingCategory}
                >
                  {savingCategory ? 'Saving...' : 'Save Category'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal: Add Unit of Measure */}
      {showUomModal && (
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
              maxWidth: '480px',
              boxShadow: '0 20px 25px -5px rgba(0,0,0,0.1)',
            }}
          >
            <h2 style={{ margin: '0 0 1rem', fontSize: '1.25rem' }}>Add Unit of Measure</h2>
            <form onSubmit={handleCreateUom}>
              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Unit Code / Symbol *
                </label>
                <input
                  type="text"
                  required
                  placeholder="e.g., EA, KG, LTR, HR"
                  value={newUom.code}
                  onChange={(e) => setNewUom({ ...newUom, code: e.target.value.toUpperCase() })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'monospace' }}
                />
              </div>

              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Unit Display Name *
                </label>
                <input
                  type="text"
                  required
                  placeholder="e.g., Each, Kilogram, Consulting Hours"
                  value={newUom.name}
                  onChange={(e) => setNewUom({ ...newUom, name: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                />
              </div>

              <div style={{ marginBottom: '1rem' }}>
                <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                  Description
                </label>
                <input
                  type="text"
                  value={newUom.description}
                  onChange={(e) => setNewUom({ ...newUom, description: e.target.value })}
                  style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
                />
              </div>

              <div style={{ marginBottom: '1.5rem', display: 'flex', alignItems: 'flex-start', gap: '0.5rem' }}>
                <input
                  type="checkbox"
                  id="chk-allow-fractions"
                  checked={newUom.allowFractions}
                  onChange={(e) => setNewUom({ ...newUom, allowFractions: e.target.checked })}
                  style={{ marginTop: '0.25rem' }}
                />
                <label htmlFor="chk-allow-fractions" style={{ fontSize: '0.85rem', cursor: 'pointer' }}>
                  <strong>Allow Fractional / Decimal Quantities (FR-CAT-003)</strong>
                  <div style={{ color: 'var(--color-text-secondary)', fontSize: '0.75rem', marginTop: '0.15rem' }}>
                    Check for continuous goods (weight, volume, duration). Leave unchecked for discrete countable items.
                  </div>
                </label>
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                <button
                  type="button"
                  className="btn btn-outline"
                  onClick={() => setShowUomModal(false)}
                  disabled={savingUom}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={savingUom}
                >
                  {savingUom ? 'Saving...' : 'Save Unit of Measure'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
