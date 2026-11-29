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
    // eslint-disable-next-line react-hooks/exhaustive-deps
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
  }, [lines]);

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
            <Link to="/requisitions" className="btn btn-sm btn-px btn-px-secondary d-inline-flex align-items-center gap-1" style={{ height: '34px' }}>
              <ArrowLeft size={14} /> Cancel
            </Link>
            <button
              type="button"
              className="btn btn-sm btn-px btn-px-secondary d-inline-flex align-items-center gap-1"
              onClick={handleValidate}
              disabled={loading}
              style={{ height: '34px' }}
            >
              <CheckCircle size={14} /> Pre-Check
            </button>
            <button
              type="button"
              className="btn btn-sm btn-px btn-px-secondary d-inline-flex align-items-center gap-1"
              onClick={handleSaveDraft}
              disabled={loading}
              style={{ height: '34px' }}
            >
              <Save size={14} /> Save Draft
            </button>
            <button
              type="button"
              className="btn btn-sm btn-px btn-px-primary d-inline-flex align-items-center gap-1"
              onClick={handleSubmit}
              disabled={loading}
              style={{ height: '34px' }}
            >
              <Send size={14} /> Submit Requisition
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
            <div className="card surface-card border-0 p-4 mb-4" style={{ background: '#FBFAF7', borderRadius: '12px' }}>
              <h2 className="h6 fw-bold mb-3" style={{ color: 'var(--px-ink-primary, #20231F)' }}>Requisition Details</h2>
              <div className="row g-3">
                <div className="col-12">
                  <label className="form-label-px" htmlFor="reqTitle">
                    Requisition Title <span className="required-star">*</span>
                  </label>
                  <input
                    id="reqTitle"
                    type="text"
                    className="form-control-px"
                    placeholder="e.g. Q4 Data Center Server Upgrades"
                    value={title}
                    onChange={(e) => setTitle(e.target.value)}
                    required
                  />
                </div>

                <div className="col-12 col-md-6">
                  <label className="form-label-px" htmlFor="reqDept">
                    Requesting Department <span className="required-star">*</span>
                  </label>
                  <select
                    id="reqDept"
                    className="form-control-px"
                    value={departmentId}
                    onChange={(e) => setDepartmentId(e.target.value)}
                    required
                    style={{ background: '#FFFFFF' }}
                  >
                    {departments.map((d) => (
                      <option key={d.id} value={d.id}>
                        {d.name} ({d.code})
                      </option>
                    ))}
                  </select>
                </div>

                <div className="col-12 col-md-6">
                  <label className="form-label-px" htmlFor="reqLoc">
                    Delivery Location
                  </label>
                  <select
                    id="reqLoc"
                    className="form-control-px"
                    value={locationId}
                    onChange={(e) => setLocationId(e.target.value)}
                    style={{ background: '#FFFFFF' }}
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
                  <label className="form-label-px" htmlFor="reqDate">
                    Required-by Date <span className="required-star">*</span>
                  </label>
                  <input
                    id="reqDate"
                    type="date"
                    className="form-control-px"
                    value={requiredByDate}
                    onChange={(e) => setRequiredByDate(e.target.value)}
                    required
                    style={{ background: '#FFFFFF' }}
                  />
                </div>

                <div className="col-12 col-md-6">
                  <label className="form-label-px" htmlFor="reqCurrency">
                    Base Currency <span className="required-star">*</span>
                  </label>
                  <select
                    id="reqCurrency"
                    className="form-control-px"
                    value={currency}
                    onChange={(e) => setCurrency(e.target.value)}
                    style={{ background: '#FFFFFF' }}
                  >
                    <option value="USD">USD ($)</option>
                    <option value="EUR">EUR (€)</option>
                    <option value="GBP">GBP (£)</option>
                    <option value="INR">INR (₹)</option>
                  </select>
                </div>

                <div className="col-12">
                  <label className="form-label-px" htmlFor="reqJustification">
                    Business Justification <span className="required-star">*</span>
                  </label>
                  <textarea
                    id="reqJustification"
                    className="form-control-px"
                    rows={3}
                    placeholder="Provide operational justification and budget context..."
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
            <div
              className="card surface-card border-0 p-4 h-100 d-flex flex-column justify-content-between"
              style={{
                background: 'linear-gradient(180deg, #FBFAF7 0%, rgba(234, 227, 215, 0.4) 100%)',
                border: '1px solid var(--px-border, rgba(51, 55, 49, 0.14))',
                borderRadius: '12px',
              }}
            >
              <div>
                <h2 className="h6 fw-bold mb-3" style={{ color: 'var(--px-ink-primary, #20231F)' }}>Requisition Summary</h2>
                <div className="d-flex align-items-baseline justify-content-between mb-2">
                  <span className="small text-secondary">Total Line Items:</span>
                  <span className="fw-semibold text-dark">{lines.length} items</span>
                </div>
                <div className="d-flex align-items-baseline justify-content-between mb-3">
                  <span className="small text-secondary">Estimated Total:</span>
                  <span className="fs-3 fw-bold num-currency text-start" style={{ color: 'var(--px-pine-primary, #195C4A)', letterSpacing: '-0.02em' }}>
                    ${grandTotal.toLocaleString(undefined, { minimumFractionDigits: 2 })}
                  </span>
                </div>
              </div>
              <div
                className="border-top pt-3 small text-secondary"
                style={{ fontSize: '0.78rem', borderColor: 'var(--px-border, rgba(51, 55, 49, 0.12))' }}
              >
                Calculated with fixed-precision arithmetic (FR-REQ-004). Approvals will route according to configured financial thresholds.
              </div>
            </div>
          </div>

          {/* Line Items Table Card */}
          <div className="col-12">
            <div className="table-enterprise-container mb-4">
              <div className="px-4 py-3 border-bottom d-flex align-items-center justify-content-between" style={{ background: '#FBFAF7' }}>
                <h2 className="h6 mb-0 fw-bold" style={{ color: 'var(--px-ink-primary, #20231F)' }}>Line Items Specification</h2>
                <button
                  type="button"
                  className="btn btn-sm btn-px btn-px-primary d-inline-flex align-items-center gap-1"
                  onClick={handleAddLine}
                  style={{ height: '32px' }}
                >
                  <Plus size={14} /> Add Line Item
                </button>
              </div>

              <div className="table-scroll">
                <table className="table-enterprise">
                  <thead>
                    <tr>
                      <th scope="col" style={{ width: '4%' }} className="ps-4">Line #</th>
                      <th scope="col" style={{ width: '20%' }}>Spend category *</th>
                      <th scope="col" style={{ width: '30%' }}>Item description *</th>
                      <th scope="col" style={{ width: '12%' }} className="col-num">Quantity *</th>
                      <th scope="col" style={{ width: '12%' }}>Unit *</th>
                      <th scope="col" style={{ width: '12%' }} className="col-num">Est. unit price *</th>
                      <th scope="col" style={{ width: '14%' }} className="col-num">Line total</th>
                      <th scope="col" style={{ width: '4%' }} className="pe-4"></th>
                    </tr>
                  </thead>
                  <tbody>
                    {lines.map((line, idx) => (
                      <tr key={idx}>
                        <td className="ps-4 text-muted fw-bold font-monospace" style={{ fontSize: '0.8125rem' }}>#{idx + 1}</td>
                        <td>
                          <select
                            aria-label={`Line ${idx + 1} Category`}
                            className="form-control-px"
                            value={line.categoryId}
                            onChange={(e) => handleLineChange(idx, 'categoryId', e.target.value)}
                            required
                            style={{ height: '34px', fontSize: '0.8125rem', background: '#FFFFFF' }}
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
                            aria-label={`Line ${idx + 1} Item Description`}
                            className="form-control-px"
                            placeholder="Detailed item description..."
                            value={line.description}
                            onChange={(e) => handleLineChange(idx, 'description', e.target.value)}
                            required
                            style={{ height: '34px', fontSize: '0.8125rem', background: '#FFFFFF' }}
                          />
                        </td>
                        <td>
                          <input
                            type="number"
                            aria-label={`Line ${idx + 1} Quantity`}
                            step="any"
                            min="0.01"
                            className="form-control-px text-end num-qty"
                            value={line.quantity}
                            onChange={(e) => handleLineChange(idx, 'quantity', parseFloat(e.target.value) || 0)}
                            required
                            style={{ height: '34px', fontSize: '0.8125rem', background: '#FFFFFF' }}
                          />
                        </td>
                        <td>
                          <select
                            aria-label={`Line ${idx + 1} Unit`}
                            className="form-control-px"
                            value={line.uomId}
                            onChange={(e) => handleLineChange(idx, 'uomId', e.target.value)}
                            required
                            style={{ height: '34px', fontSize: '0.8125rem', background: '#FFFFFF' }}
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
                            aria-label={`Line ${idx + 1} Estimated Unit Price`}
                            step="0.01"
                            min="0.01"
                            className="form-control-px text-end num-currency"
                            value={line.estimatedUnitPrice}
                            onChange={(e) =>
                              handleLineChange(idx, 'estimatedUnitPrice', parseFloat(e.target.value) || 0)
                            }
                            required
                            style={{ height: '34px', fontSize: '0.8125rem', background: '#FFFFFF' }}
                          />
                        </td>
                        <td className="col-num num-currency fw-bold" style={{ color: 'var(--px-ink-primary, #20231F)' }}>
                          ${line.lineTotal.toLocaleString(undefined, { minimumFractionDigits: 2 })}
                        </td>
                        <td className="pe-4 text-center">
                          <button
                            type="button"
                            className="btn btn-sm btn-px btn-px-quiet p-1"
                            disabled={lines.length <= 1}
                            onClick={() => handleRemoveLine(idx)}
                            title="Remove line"
                            style={{ color: 'var(--px-danger, #A83B35)', height: '28px', width: '28px' }}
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
