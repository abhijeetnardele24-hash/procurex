import React, { useState, useEffect } from 'react';
import { useNavigate, useParams, Link } from 'react-router-dom';
import { requisitionApi } from '../../api/requisitionApi';
import { organizationApi } from '../../api/organizationApi';
import { catalogApi } from '../../api/catalogApi';
import { Department, Location, Category, UnitOfMeasure } from '../../types';
import { ControlStrip } from '../../components/layout/ControlStrip';
import { Plus, Trash2, Save, Send, CheckCircle, AlertCircle, ArrowLeft } from 'lucide-react';

interface FormLine {
  id?: string;
  lineNumber: number;
  categoryId: string;
  description: string;
  quantity: number;
  uomId: string;
  estimatedUnitPrice: number;
  lineTotal: number;
}

export const RequisitionFormView: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const isEdit = Boolean(id);
  const navigate = useNavigate();

  // Reference data
  const [departments, setDepartments] = useState<Department[]>([]);
  const [locations, setLocations] = useState<Location[]>([]);
  const [categories, setCategories] = useState<Category[]>([]);
  const [units, setUnits] = useState<UnitOfMeasure[]>([]);

  // Form states
  const [title, setTitle] = useState('');
  const [departmentId, setDepartmentId] = useState('');
  const [locationId, setLocationId] = useState('');
  const [requiredByDate, setRequiredByDate] = useState('');
  const [justification, setJustification] = useState('');
  const [currency, setCurrency] = useState('USD');
  const [lines, setLines] = useState<FormLine[]>([
    {
      lineNumber: 1,
      categoryId: '',
      description: '',
      quantity: 1,
      uomId: '',
      estimatedUnitPrice: 0,
      lineTotal: 0,
    },
  ]);

  const [grandTotal, setGrandTotal] = useState<number>(0);
  const [loading, setLoading] = useState(false);
  const [initialLoading, setInitialLoading] = useState(isEdit);
  const [validationErrors, setValidationErrors] = useState<string[]>([]);
  const [validationWarnings, setValidationWarnings] = useState<string[]>([]);
  const [validationSuccess, setValidationSuccess] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Load reference datasets
  useEffect(() => {
    Promise.all([
      organizationApi.listDepartments(),
      organizationApi.listLocations(),
      catalogApi.listCategories(),
      catalogApi.listUnitsOfMeasure(),
    ]).then(([depts, locs, cats, uoms]) => {
      setDepartments(depts);
      setLocations(locs);
      setCategories(cats);
      setUnits(uoms);

      if (depts.length > 0 && !departmentId) setDepartmentId(depts[0].id);
      if (locs.length > 0 && !locationId) setLocationId(locs[0].id);
      if (cats.length > 0 && lines[0].categoryId === '') {
        setLines((prev) => prev.map((l) => ({ ...l, categoryId: cats[0].id })));
      }
      if (uoms.length > 0 && lines[0].uomId === '') {
        setUnitsDefaults(uoms[0].id);
      }
    });
  }, []);

  const setUnitsDefaults = (defaultUomId: string) => {
    setLines((prev) => prev.map((l) => (l.uomId ? l : { ...l, uomId: defaultUomId })));
  };

  // If in edit mode, fetch existing requisition
  useEffect(() => {
    if (isEdit && id) {
      requisitionApi
        .getById(id)
        .then((req) => {
          setTitle(req.title);
          setDepartmentId(req.departmentId);
          setLocationId(req.locationId || '');
          setRequiredByDate(req.requiredByDate);
          setJustification(req.justification);
          setCurrency(req.currency);

          if (req.lines && req.lines.length > 0) {
            setLines(
              req.lines.map((l) => ({
                id: l.id,
                lineNumber: l.lineNumber,
                categoryId: l.categoryId,
                description: l.description,
                quantity: Number(l.quantity),
                uomId: l.uomId,
                estimatedUnitPrice: Number(l.estimatedUnitPrice),
                lineTotal: Number(l.lineTotal),
              }))
            );
          }
          setGrandTotal(Number(req.totalAmount));
        })
        .catch((err) => setError(err.message))
        .finally(() => setInitialLoading(false));
    }
  }, [id, isEdit]);

  // Recalculate line totals and grand total (FR-REQ-004)
  useEffect(() => {
    let sum = 0;
    for (const l of lines) {
      const q = isNaN(l.quantity) ? 0 : l.quantity;
      const p = isNaN(l.estimatedUnitPrice) ? 0 : l.estimatedUnitPrice;
      sum += Math.round(q * p * 100) / 100;
    }
    setGrandTotal(Math.round(sum * 100) / 100);
  }, [lines.map((l) => `${l.quantity}-${l.estimatedUnitPrice}`).join(',')]);

  const handleLineChange = (index: number, field: keyof FormLine, value: any) => {
    setLines((prev) => {
      const updated = [...prev];
      updated[index] = { ...updated[index], [field]: value };
      return updated;
    });
    setValidationSuccess(false);
  };

  const handleAddLine = () => {
    const defaultCatId = categories.length > 0 ? categories[0].id : '';
    const defaultUomId = units.length > 0 ? units[0].id : '';

    setLines((prev) => [
      ...prev,
      {
        lineNumber: prev.length + 1,
        categoryId: defaultCatId,
        description: '',
        quantity: 1,
        uomId: defaultUomId,
        estimatedUnitPrice: 0,
        lineTotal: 0,
      },
    ]);
  };

  const handleRemoveLine = (index: number) => {
    if (lines.length <= 1) return;
    setLines((prev) =>
      prev
        .filter((_, idx) => idx !== index)
        .map((line, idx) => ({ ...line, lineNumber: idx + 1 }))
    );
  };

  const buildPayload = () => ({
    title,
    departmentId,
    locationId: locationId || undefined,
    requiredByDate,
    justification,
    currency,
    lines: lines.map((l, idx) => ({
      lineNumber: idx + 1,
      categoryId: l.categoryId,
      description: l.description,
      quantity: l.quantity,
      uomId: l.uomId,
      estimatedUnitPrice: l.estimatedUnitPrice,
      specifications: { source: 'MANUAL_ENTRY' },
    })),
  });

  const handleSaveDraft = async () => {
    setError(null);
    setLoading(true);
    try {
      if (isEdit && id) {
        await requisitionApi.updateDraft(id, buildPayload());
        navigate(`/requisitions/${id}`);
      } else {
        const created = await requisitionApi.createDraft(buildPayload());
        navigate(`/requisitions/${created.id}`);
      }
    } catch (err: any) {
      setError(err.message || 'Failed to save requisition draft');
    } finally {
      setLoading(false);
    }
  };

  const handleValidate = async () => {
    setError(null);
    setLoading(true);
    try {
      let targetId = id;
      if (!isEdit || !id) {
        const created = await requisitionApi.createDraft(buildPayload());
        targetId = created.id;
      } else {
        await requisitionApi.updateDraft(id, buildPayload());
      }

      if (targetId) {
        const res = await requisitionApi.validate(targetId);
        setValidationErrors(res.errors || []);
        setValidationWarnings(res.warnings || []);
        setValidationSuccess(res.valid);
      }
    } catch (err: any) {
      setError(err.message || 'Validation request failed');
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = async () => {
    setError(null);
    setLoading(true);
    try {
      let targetId = id;
      if (!isEdit || !id) {
        const created = await requisitionApi.createDraft(buildPayload());
        targetId = created.id;
      } else {
        await requisitionApi.updateDraft(id, buildPayload());
      }

      if (targetId) {
        await requisitionApi.submit(targetId);
        navigate(`/requisitions/${targetId}`);
      }
    } catch (err: any) {
      setError(err.message || 'Failed to submit requisition');
    } finally {
      setLoading(false);
    }
  };

  if (initialLoading) {
    return (
      <div className="p-5 text-center text-muted">
        <div className="spinner-border spinner-border-sm text-primary me-2" role="status" />
        Loading requisition details...
      </div>
    );
  }

  return (
    <div>
      <ControlStrip
        title={isEdit ? 'Edit Purchase Requisition' : 'Create Purchase Requisition'}
        subtitle={isEdit ? 'Revise line items and resubmit for approval' : 'Draft new requirement specifications'}
        breadcrumbs={[
          { label: 'ProcureX', href: '/' },
          { label: 'Requisitions', href: '/requisitions' },
          { label: isEdit ? 'Edit Draft' : 'New Requisition' },
        ]}
        actions={
          <div className="d-flex align-items-center gap-2">
            <Link to="/requisitions" className="btn btn-outline-secondary d-flex align-items-center gap-1">
              <ArrowLeft size={16} /> Cancel
            </Link>
            <button
              type="button"
              className="btn btn-outline-primary d-flex align-items-center gap-1"
              onClick={handleValidate}
              disabled={loading}
            >
              <CheckCircle size={16} /> Validate
            </button>
            <button
              type="button"
              className="btn btn-secondary d-flex align-items-center gap-1"
              onClick={handleSaveDraft}
              disabled={loading}
            >
              <Save size={16} /> Save Draft
            </button>
            <button
              type="button"
              className="btn btn-primary d-flex align-items-center gap-1"
              onClick={handleSubmit}
              disabled={loading}
            >
              <Send size={16} /> Submit for Approval
            </button>
          </div>
        }
      />

      <div className="container-fluid px-4 pb-5">
        {error && (
          <div className="alert alert-danger d-flex align-items-center gap-2 py-2 mb-4" role="alert">
            <AlertCircle size={18} />
            <div>{error}</div>
          </div>
        )}

        {validationSuccess && (
          <div className="alert alert-success d-flex align-items-center gap-2 py-2 mb-4" role="alert">
            <CheckCircle size={18} />
            <div>Requisition passed all business validations and is ready for submission!</div>
          </div>
        )}

        {validationErrors.length > 0 && (
          <div className="alert alert-danger py-2 mb-4" role="alert">
            <div className="fw-bold mb-1 d-flex align-items-center gap-2">
              <AlertCircle size={16} /> Validation Issues Found:
            </div>
            <ul className="mb-0 ps-3 small">
              {validationErrors.map((err, i) => (
                <li key={i}>{err}</li>
              ))}
            </ul>
          </div>
        )}

        {validationWarnings.length > 0 && (
          <div className="alert alert-warning py-2 mb-4" role="alert">
            <div className="fw-bold mb-1 d-flex align-items-center gap-2">
              <AlertCircle size={16} /> Validation Warnings:
            </div>
            <ul className="mb-0 ps-3 small">
              {validationWarnings.map((warn, i) => (
                <li key={i}>{warn}</li>
              ))}
            </ul>
          </div>
        )}

        <div className="row g-4">
          {/* Header Card */}
          <div className="col-12 col-lg-8">
            <div className="card border-0 shadow-sm p-4 mb-4">
              <h2 className="h6 fw-bold text-dark mb-3">Requisition Information</h2>
              <div className="row g-3">
                <div className="col-12">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="reqTitle">
                    Requisition Title *
                  </label>
                  <input
                    id="reqTitle"
                    type="text"
                    className="form-control"
                    placeholder="e.g. Q4 Data Center Server Upgrades"
                    value={title}
                    onChange={(e) => setTitle(e.target.value)}
                    required
                  />
                </div>

                <div className="col-12 col-md-6">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="reqDept">
                    Requesting Department *
                  </label>
                  <select
                    id="reqDept"
                    className="form-select"
                    value={departmentId}
                    onChange={(e) => setDepartmentId(e.target.value)}
                    required
                  >
                    {departments.map((d) => (
                      <option key={d.id} value={d.id}>
                        {d.name} ({d.code})
                      </option>
                    ))}
                  </select>
                </div>

                <div className="col-12 col-md-6">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="reqLoc">
                    Delivery Location
                  </label>
                  <select
                    id="reqLoc"
                    className="form-select"
                    value={locationId}
                    onChange={(e) => setLocationId(e.target.value)}
                  >
                    <option value="">Select Location</option>
                    {locations.map((l) => (
                      <option key={l.id} value={l.id}>
                        {l.name} ({l.code})
                      </option>
                    ))}
                  </select>
                </div>

                <div className="col-12 col-md-6">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="reqDate">
                    Required-by Date *
                  </label>
                  <input
                    id="reqDate"
                    type="date"
                    className="form-control"
                    value={requiredByDate}
                    onChange={(e) => setRequiredByDate(e.target.value)}
                    required
                  />
                </div>

                <div className="col-12 col-md-6">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="reqCurrency">
                    Currency *
                  </label>
                  <select
                    id="reqCurrency"
                    className="form-select"
                    value={currency}
                    onChange={(e) => setCurrency(e.target.value)}
                  >
                    <option value="USD">USD ($)</option>
                    <option value="EUR">EUR (€)</option>
                    <option value="GBP">GBP (£)</option>
                    <option value="INR">INR (₹)</option>
                  </select>
                </div>

                <div className="col-12">
                  <label className="form-label small fw-semibold text-secondary" htmlFor="reqJustification">
                    Business Justification *
                  </label>
                  <textarea
                    id="reqJustification"
                    className="form-control"
                    rows={3}
                    placeholder="Provide justification and budget context..."
                    value={justification}
                    onChange={(e) => setJustification(e.target.value)}
                    required
                  />
                </div>
              </div>
            </div>
          </div>

          {/* Totals Summary Card */}
          <div className="col-12 col-lg-4">
            <div className="card border-0 shadow-sm p-4 bg-primary-subtle text-primary border-primary-subtle">
              <h2 className="h6 fw-bold mb-3">Requisition Financial Summary</h2>
              <div className="d-flex align-items-baseline justify-content-between mb-2">
                <span className="small text-muted">Total Line Items:</span>
                <span className="fw-bold">{lines.length} items</span>
              </div>
              <div className="d-flex align-items-baseline justify-content-between mb-3">
                <span className="small text-muted">Estimated Grand Total:</span>
                <span className="fs-3 fw-bold font-monospace text-primary">
                  ${grandTotal.toLocaleString(undefined, { minimumFractionDigits: 2 })}
                </span>
              </div>
              <div className="border-top pt-3 small text-muted">
                Calculated using fixed-precision arithmetic (FR-REQ-004). Approvals will route according to configured financial thresholds.
              </div>
            </div>
          </div>

          {/* Line Items Table Card (FR-REQ-002, FR-REQ-003, FR-REQ-004) */}
          <div className="col-12">
            <div className="card border-0 shadow-sm">
              <div className="card-header bg-white py-3 d-flex align-items-center justify-content-between">
                <h2 className="h6 mb-0 fw-bold">Line Items Specification</h2>
                <button
                  type="button"
                  className="btn btn-sm btn-outline-primary d-flex align-items-center gap-1"
                  onClick={handleAddLine}
                >
                  <Plus size={14} /> Add Line Item
                </button>
              </div>

              <div className="table-responsive">
                <table className="table align-middle mb-0" style={{ fontSize: '0.875rem' }}>
                  <thead className="table-light text-uppercase small text-muted">
                    <tr>
                      <th style={{ width: '4%' }}>#</th>
                      <th style={{ width: '20%' }}>Category *</th>
                      <th style={{ width: '30%' }}>Item Description *</th>
                      <th style={{ width: '12%' }}>Quantity *</th>
                      <th style={{ width: '14%' }}>Unit of Measure *</th>
                      <th style={{ width: '14%' }}>Est. Unit Price ($) *</th>
                      <th style={{ width: '14%' }} className="text-end">Line Total ($)</th>
                      <th style={{ width: '4%' }}></th>
                    </tr>
                  </thead>
                  <tbody>
                    {lines.map((line, idx) => (
                      <tr key={idx}>
                        <td className="text-muted fw-bold">{idx + 1}</td>
                        <td>
                          <select
                            className="form-select form-select-sm"
                            value={line.categoryId}
                            onChange={(e) => handleLineChange(idx, 'categoryId', e.target.value)}
                            required
                          >
                            {categories.map((c) => (
                              <option key={c.id} value={c.id}>
                                {c.name}
                              </option>
                            ))}
                          </select>
                        </td>
                        <td>
                          <input
                            type="text"
                            className="form-control form-control-sm"
                            placeholder="Detailed item or service description..."
                            value={line.description}
                            onChange={(e) => handleLineChange(idx, 'description', e.target.value)}
                            required
                          />
                        </td>
                        <td>
                          <input
                            type="number"
                            step="any"
                            min="0.01"
                            className="form-control form-control-sm text-end"
                            value={line.quantity}
                            onChange={(e) => handleLineChange(idx, 'quantity', parseFloat(e.target.value) || 0)}
                            required
                          />
                        </td>
                        <td>
                          <select
                            className="form-select form-select-sm"
                            value={line.uomId}
                            onChange={(e) => handleLineChange(idx, 'uomId', e.target.value)}
                            required
                          >
                            {units.map((u) => (
                              <option key={u.id} value={u.id}>
                                {u.name} ({u.code})
                              </option>
                            ))}
                          </select>
                        </td>
                        <td>
                          <input
                            type="number"
                            step="0.01"
                            min="0.01"
                            className="form-control form-control-sm text-end"
                            value={line.estimatedUnitPrice}
                            onChange={(e) =>
                              handleLineChange(idx, 'estimatedUnitPrice', parseFloat(e.target.value) || 0)
                            }
                            required
                          />
                        </td>
                        <td className="text-end fw-bold font-monospace text-dark">
                          ${line.lineTotal.toLocaleString(undefined, { minimumFractionDigits: 2 })}
                        </td>
                        <td>
                          <button
                            type="button"
                            className="btn btn-sm btn-outline-danger border-0 p-1"
                            disabled={lines.length <= 1}
                            onClick={() => handleRemoveLine(idx)}
                            title="Remove line"
                          >
                            <Trash2 size={14} />
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
