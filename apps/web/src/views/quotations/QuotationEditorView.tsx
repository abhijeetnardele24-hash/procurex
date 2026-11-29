import React, { useState, useEffect, useCallback } from 'react';
import { useParams, useSearchParams, useNavigate, Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { rfqApi, RfqDetail } from '../../api/rfqApi';
import {
  quotationApi,
  QuotationDetail,
  QuotationLineInput,
  CreateQuotationPayload,
  UpdateQuotationPayload,
} from '../../api/quotationApi';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ModalDialog, ConfirmDialog } from '../../components/common/ModalDialog';
import {
  ArrowLeft,
  Save,
  Send,
  AlertTriangle,
  Clock,
  DollarSign,
  Ban,
  FileCheck,
} from 'lucide-react';

export const QuotationEditorView: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const [searchParams] = useSearchParams();
  const rfqIdParam = searchParams.get('rfqId');
  const navigate = useNavigate();
  const { hasRole } = useAuth();
  const isVendor = hasRole('VENDOR_USER');

  const [rfq, setRfq] = useState<RfqDetail | null>(null);
  const [quotation, setQuotation] = useState<QuotationDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  // Form Fields
  const [currency, setCurrency] = useState('USD');
  const [validUntil, setValidUntil] = useState('');
  const [leadTimeDays, setLeadTimeDays] = useState<number>(14);
  const [paymentTerms, setPaymentTerms] = useState('Net 30');
  const [warrantyTerms, setWarrantyTerms] = useState('1 Year Standard');
  const [submissionNotes, setSubmissionNotes] = useState('');
  const [taxAmount, setTaxAmount] = useState<number>(0);
  const [shippingAmount, setShippingAmount] = useState<number>(0);

  // Line items state
  const [lines, setLines] = useState<
    Array<{
      rfqLineId: string;
      description: string;
      quantity: number;
      unitPrice: number;
      leadTimeDays: number;
      partNumber: string;
      manufacturer: string;
      notes: string;
    }>
  >([]);

  // Confirmation & withdrawal modals
  const [showSubmitConfirm, setShowSubmitConfirm] = useState(false);
  const [showWithdrawModal, setShowWithdrawModal] = useState(false);
  const [withdrawReason, setWithdrawReason] = useState('');
  const [withdrawing, setWithdrawing] = useState(false);

  const loadData = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);

      if (id) {
        // Existing quotation
        const quote = await quotationApi.getById(id);
        setQuotation(quote);
        setCurrency(quote.currency || 'USD');
        setValidUntil(quote.validUntil || '');
        setLeadTimeDays(quote.leadTimeDays || 14);
        setPaymentTerms(quote.paymentTerms || '');
        setWarrantyTerms(quote.warrantyTerms || '');
        setSubmissionNotes(quote.submissionNotes || '');
        setTaxAmount(quote.taxAmount || 0);
        setShippingAmount(quote.shippingAmount || 0);

        setLines(
          quote.lines.map((l) => ({
            rfqLineId: l.rfqLineId,
            description: l.rfqLineDescription,
            quantity: l.quantity,
            unitPrice: l.unitPrice || 0,
            leadTimeDays: l.leadTimeDays || 14,
            partNumber: l.partNumber || '',
            manufacturer: l.manufacturer || '',
            notes: l.notes || '',
          }))
        );

        // Fetch RFQ metadata
        const rfqDetail = await rfqApi.getById(quote.rfqId);
        setRfq(rfqDetail);
      } else if (rfqIdParam) {
        // Creating new quotation against RFQ
        const rfqDetail = await rfqApi.getById(rfqIdParam);
        setRfq(rfqDetail);
        setCurrency(rfqDetail.currency || 'USD');

        // Initialize lines from RFQ lines
        setLines(
          rfqDetail.lines.map((rl) => ({
            rfqLineId: rl.id,
            description: rl.description,
            quantity: rl.quantity,
            unitPrice: rl.targetUnitPrice || 0,
            leadTimeDays: 14,
            partNumber: '',
            manufacturer: '',
            notes: '',
          }))
        );
      } else {
        setError('No RFQ or quotation specified.');
      }
    } catch (err: any) {
      setError(err?.message || 'Failed to load quotation details');
    } finally {
      setLoading(false);
    }
  }, [id, rfqIdParam]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleLinePriceChange = (index: number, price: number) => {
    setLines((prev) => {
      const next = [...prev];
      next[index] = { ...next[index], unitPrice: Math.max(0, price) };
      return next;
    });
  };

  const handleLineLeadTimeChange = (index: number, days: number) => {
    setLines((prev) => {
      const next = [...prev];
      next[index] = { ...next[index], leadTimeDays: Math.max(1, days) };
      return next;
    });
  };

  const handleLineStringChange = (
    index: number,
    field: 'partNumber' | 'manufacturer' | 'notes',
    val: string
  ) => {
    setLines((prev) => {
      const next = [...prev];
      next[index] = { ...next[index], [field]: val };
      return next;
    });
  };

  // Calculations
  const calculatedSubtotal = lines.reduce(
    (sum, l) => sum + (l.unitPrice || 0) * (l.quantity || 0),
    0
  );
  const calculatedTotal = calculatedSubtotal + Number(taxAmount || 0) + Number(shippingAmount || 0);

  const handleSaveDraft = async () => {
    try {
      setSaving(true);
      setError(null);

      const lineInputs: QuotationLineInput[] = lines.map((l) => ({
        rfqLineId: l.rfqLineId,
        unitPrice: l.unitPrice,
        quantity: l.quantity,
        leadTimeDays: l.leadTimeDays,
        partNumber: l.partNumber,
        manufacturer: l.manufacturer,
        notes: l.notes,
      }));

      if (quotation) {
        // Update draft
        const payload: UpdateQuotationPayload = {
          validUntil: validUntil || undefined,
          leadTimeDays: Number(leadTimeDays),
          paymentTerms,
          warrantyTerms,
          submissionNotes,
          taxAmount: Number(taxAmount),
          shippingAmount: Number(shippingAmount),
          lines: lineInputs,
        };
        const updated = await quotationApi.updateDraft(quotation.id, payload);
        setQuotation(updated);
        setSuccessMsg('Draft revised successfully! Version ' + updated.version);
      } else if (rfq) {
        // Create draft
        const payload: CreateQuotationPayload = {
          rfqId: rfq.id,
          currency,
          validUntil: validUntil || undefined,
          leadTimeDays: Number(leadTimeDays),
          paymentTerms,
          warrantyTerms,
          submissionNotes,
          taxAmount: Number(taxAmount),
          shippingAmount: Number(shippingAmount),
          lines: lineInputs,
        };
        const created = await quotationApi.createDraft(payload);
        setQuotation(created);
        setSuccessMsg('Quotation draft ' + created.quotationNumber + ' created!');
        navigate(`/quotations/${created.id}`, { replace: true });
      }
    } catch (err: any) {
      setError(err?.message || 'Failed to save quotation draft');
    } finally {
      setSaving(false);
    }
  };

  const handleSubmit = () => {
    if (!quotation) {
      setError('Please save draft first before submitting.');
      return;
    }
    setShowSubmitConfirm(true);
  };

  const handleConfirmedSubmit = async () => {
    if (!quotation) return;
    try {
      setSaving(true);
      setError(null);
      const submitted = await quotationApi.submit(quotation.id);
      setQuotation(submitted);
      setShowSubmitConfirm(false);
      setSuccessMsg('Quotation submitted successfully! It is now sealed for evaluation.');
    } catch (err: any) {
      setError(err?.message || 'Failed to submit quotation');
    } finally {
      setSaving(false);
    }
  };

  const handleWithdraw = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!quotation || !withdrawReason.trim()) return;

    try {
      setWithdrawing(true);
      setError(null);
      const res = await quotationApi.withdraw(quotation.id, withdrawReason.trim());
      setQuotation(res);
      setShowWithdrawModal(false);
      setSuccessMsg('Quotation withdrawn.');
    } catch (err: any) {
      setError(err?.message || 'Failed to withdraw quotation');
    } finally {
      setWithdrawing(false);
    }
  };

  if (loading) {
    return (
      <div className="p-4 text-center">
        <div className="spinner-border text-primary" role="status" />
        <p className="mt-2 text-muted">Loading quotation details...</p>
      </div>
    );
  }

  const isEditable = !quotation || quotation.status === 'DRAFT';

  return (
    <div className="container-fluid py-4">
      {/* Header */}
      <div className="d-flex align-items-center justify-content-between mb-4">
        <div className="d-flex align-items-center gap-3">
          <Link
            to={rfq ? `/rfqs/${rfq.id}` : '/rfqs'}
            className="btn btn-outline-secondary btn-sm d-flex align-items-center gap-1"
          >
            <ArrowLeft size={16} /> Back to RFQ
          </Link>
          <div>
            <div className="d-flex align-items-center gap-2">
              <h2 className="mb-0 fw-bold">
                {quotation ? `Quotation ${quotation.quotationNumber}` : 'Prepare Quotation'}
              </h2>
              {quotation && <StatusBadge status={quotation.status} />}
              {quotation && (
                <span className="badge bg-secondary">v{quotation.version}</span>
              )}
              {quotation?.isLate && (
                <span className="badge bg-warning text-dark d-flex align-items-center gap-1">
                  <Clock size={12} /> Late Submission
                </span>
              )}
            </div>
            <p className="text-muted small mb-0 mt-1">
              RFQ: <strong>{rfq?.rfqNumber}</strong> - {rfq?.title}
            </p>
          </div>
        </div>

        {/* Action Buttons */}
        <div className="d-flex align-items-center gap-2">
          {isVendor && isEditable && (
            <>
              <button
                type="button"
                className="btn btn-outline-primary d-flex align-items-center gap-1"
                onClick={handleSaveDraft}
                disabled={saving}
              >
                <Save size={16} /> {saving ? 'Saving...' : 'Save Draft'}
              </button>
              {quotation && (
                <button
                  type="button"
                  className="btn btn-primary d-flex align-items-center gap-1"
                  onClick={handleSubmit}
                  disabled={saving}
                >
                  <Send size={16} /> Submit Quotation
                </button>
              )}
            </>
          )}

          {isVendor && quotation && quotation.status === 'SUBMITTED' && (
            <button
              type="button"
              className="btn btn-outline-danger d-flex align-items-center gap-1"
              onClick={() => setShowWithdrawModal(true)}
            >
              <Ban size={16} /> Withdraw Quotation
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="alert alert-danger alert-dismissible fade show" role="alert">
          <AlertTriangle size={18} className="me-2" />
          {error}
          <button type="button" className="btn-close" onClick={() => setError(null)} />
        </div>
      )}

      {successMsg && (
        <div className="alert alert-success alert-dismissible fade show" role="alert">
          <FileCheck size={18} className="me-2" />
          {successMsg}
          <button type="button" className="btn-close" onClick={() => setSuccessMsg(null)} />
        </div>
      )}

      {quotation?.status === 'WITHDRAWN' && (
        <div className="alert alert-secondary">
          <h6 className="fw-bold mb-1">Quotation Withdrawn</h6>
          <p className="mb-0 small">
            Reason: <em>{quotation.withdrawalReason}</em>
          </p>
        </div>
      )}

      <div className="row g-4">
        {/* Left: Line Items Pricing */}
        <div className="col-lg-8">
          <div className="card shadow-sm border-0 mb-4">
            <div className="card-header bg-white py-3 border-bottom d-flex align-items-center justify-content-between">
              <h5 className="card-title mb-0 fw-semibold">Quotation Line Items</h5>
              <span className="badge bg-light text-dark">{lines.length} Items</span>
            </div>
            <div className="table-responsive">
              <table className="table table-hover align-middle mb-0">
                <thead className="table-light small text-uppercase">
                  <tr>
                    <th>Item Description</th>
                    <th style={{ width: '100px' }}>Quantity</th>
                    <th style={{ width: '150px' }}>Unit Price ({currency})</th>
                    <th style={{ width: '100px' }}>Lead Time</th>
                    <th style={{ width: '130px' }} className="text-end">Line Total</th>
                  </tr>
                </thead>
                <tbody>
                  {lines.map((line, idx) => (
                    <React.Fragment key={line.rfqLineId || idx}>
                      <tr>
                        <td>
                          <div className="fw-medium">{line.description}</div>
                          {isEditable && (
                            <div className="row g-2 mt-1">
                              <div className="col-12 col-sm-6">
                                <input
                                  type="text"
                                  aria-label={`Line ${idx + 1} Part Number`}
                                  className="form-control form-control-sm"
                                  placeholder="Part Number"
                                  value={line.partNumber}
                                  onChange={(e) =>
                                    handleLineStringChange(idx, 'partNumber', e.target.value)
                                  }
                                />
                              </div>
                              <div className="col-12 col-sm-6">
                                <input
                                  type="text"
                                  aria-label={`Line ${idx + 1} Manufacturer`}
                                  className="form-control form-control-sm"
                                  placeholder="Manufacturer"
                                  value={line.manufacturer}
                                  onChange={(e) =>
                                    handleLineStringChange(idx, 'manufacturer', e.target.value)
                                  }
                                />
                              </div>
                            </div>
                          )}
                          {!isEditable && (line.partNumber || line.manufacturer) && (
                            <div className="small text-muted mt-1">
                              {line.manufacturer && <span>Mfg: {line.manufacturer} </span>}
                              {line.partNumber && <span>(P/N: {line.partNumber})</span>}
                            </div>
                          )}
                        </td>
                        <td>
                          <span className="badge bg-light text-dark fs-6">{line.quantity}</span>
                        </td>
                        <td>
                          {isEditable ? (
                            <div className="input-group input-group-sm">
                              <span className="input-group-text">$</span>
                              <input
                                type="number"
                                aria-label={`Line ${idx + 1} Unit Price`}
                                step="0.01"
                                min="0"
                                className="form-control"
                                value={line.unitPrice}
                                onChange={(e) =>
                                  handleLinePriceChange(idx, parseFloat(e.target.value) || 0)
                                }
                              />
                            </div>
                          ) : (
                            <span className="fw-semibold">
                              {line.unitPrice != null
                                ? `$${Number(line.unitPrice).toFixed(2)}`
                                : '[Sealed]'}
                            </span>
                          )}
                        </td>
                        <td>
                          {isEditable ? (
                            <div className="input-group input-group-sm">
                              <input
                                type="number"
                                aria-label={`Line ${idx + 1} Lead Time Days`}
                                min="1"
                                className="form-control"
                                value={line.leadTimeDays}
                                onChange={(e) =>
                                  handleLineLeadTimeChange(idx, parseInt(e.target.value) || 1)
                                }
                              />
                              <span className="input-group-text">d</span>
                            </div>
                          ) : (
                            <span>{line.leadTimeDays} days</span>
                          )}
                        </td>
                        <td className="text-end fw-bold">
                          {line.unitPrice != null
                            ? `$${(line.unitPrice * line.quantity).toFixed(2)}`
                            : '[Sealed]'}
                        </td>
                      </tr>
                    </React.Fragment>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {/* Commercial & Contract Terms */}
          <div className="card shadow-sm border-0">
            <div className="card-header bg-white py-3 border-bottom">
              <h5 className="card-title mb-0 fw-semibold">Commercial Terms & Guarantees</h5>
            </div>
            <div className="card-body">
              <div className="row g-3">
                <div className="col-md-6">
                  <label className="form-label small fw-semibold" htmlFor="quote-payment-terms">Payment Terms</label>
                  <input
                    id="quote-payment-terms"
                    type="text"
                    className="form-control"
                    placeholder="e.g. Net 30, Net 60, Advance 20%"
                    value={paymentTerms}
                    onChange={(e) => setPaymentTerms(e.target.value)}
                    disabled={!isEditable}
                  />
                </div>
                <div className="col-md-6">
                  <label className="form-label small fw-semibold" htmlFor="quote-warranty-terms">Warranty Terms</label>
                  <input
                    id="quote-warranty-terms"
                    type="text"
                    className="form-control"
                    placeholder="e.g. 1 Year Manufacturer Replacement"
                    value={warrantyTerms}
                    onChange={(e) => setWarrantyTerms(e.target.value)}
                    disabled={!isEditable}
                  />
                </div>
                <div className="col-12">
                  <label className="form-label small fw-semibold" htmlFor="quote-submission-notes">Submission Notes</label>
                  <textarea
                    id="quote-submission-notes"
                    rows={3}
                    className="form-control"
                    placeholder="Additional remarks or commercial qualifications..."
                    value={submissionNotes}
                    onChange={(e) => setSubmissionNotes(e.target.value)}
                    disabled={!isEditable}
                  />
                </div>
              </div>
            </div>
          </div>
        </div>

        {/* Right: Summary Breakdown Card */}
        <div className="col-lg-4">
          <div className="card shadow-sm border-0 sticky-top" style={{ top: '1rem' }}>
            <div className="card-header bg-white py-3 border-bottom">
              <h5 className="card-title mb-0 fw-semibold d-flex align-items-center gap-2">
                <DollarSign size={18} className="text-success" /> Commercial Summary
              </h5>
            </div>
            <div className="card-body">
              <div className="d-flex justify-content-between mb-2">
                <span className="text-muted">Currency</span>
                <span className="fw-semibold">{currency}</span>
              </div>
              <div className="d-flex justify-content-between mb-2">
                <span className="text-muted">Subtotal</span>
                <span className="fw-semibold">${calculatedSubtotal.toFixed(2)}</span>
              </div>

              <div className="mb-2">
                <label className="form-label small text-muted mb-1" htmlFor="quote-tax-amount">Taxes / Duties ({currency})</label>
                {isEditable ? (
                  <input
                    id="quote-tax-amount"
                    type="number"
                    step="0.01"
                    min="0"
                    className="form-control form-control-sm text-end"
                    value={taxAmount}
                    onChange={(e) => setTaxAmount(parseFloat(e.target.value) || 0)}
                  />
                ) : (
                  <div className="fw-semibold text-end">${Number(taxAmount).toFixed(2)}</div>
                )}
              </div>

              <div className="mb-3">
                <label className="form-label small text-muted mb-1" htmlFor="quote-shipping-amount">Freight / Shipping ({currency})</label>
                {isEditable ? (
                  <input
                    id="quote-shipping-amount"
                    type="number"
                    step="0.01"
                    min="0"
                    className="form-control form-control-sm text-end"
                    value={shippingAmount}
                    onChange={(e) => setShippingAmount(parseFloat(e.target.value) || 0)}
                  />
                ) : (
                  <div className="fw-semibold text-end">${Number(shippingAmount).toFixed(2)}</div>
                )}
              </div>

              <hr />

              <div className="d-flex justify-content-between align-items-center mb-3">
                <span className="fs-5 fw-bold">Total Bid Price</span>
                <span className="fs-4 fw-bold text-success">${calculatedTotal.toFixed(2)}</span>
              </div>

              <div className="mb-3">
                <label className="form-label small text-muted mb-1" htmlFor="quote-valid-until">Quote Validity Date</label>
                {isEditable ? (
                  <input
                    id="quote-valid-until"
                    type="date"
                    className="form-control form-control-sm"
                    value={validUntil}
                    onChange={(e) => setValidUntil(e.target.value)}
                  />
                ) : (
                  <div className="fw-semibold">{validUntil || 'Not specified'}</div>
                )}
              </div>

              <div className="alert alert-light border small text-muted mb-0">
                <Clock size={14} className="me-1" />
                Submitted quotations are sealed until the RFQ response deadline passes.
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Submit Bid Confirmation Dialog */}
      <ConfirmDialog
        isOpen={showSubmitConfirm}
        title="Submit Sealed Quotation"
        message="Submitting this quotation will freeze your commercial pricing and line items until the RFQ response deadline closes. Proceed with formal submission?"
        confirmLabel="Submit Sealed Bid"
        variant="success"
        isConfirming={saving}
        onConfirm={handleConfirmedSubmit}
        onCancel={() => setShowSubmitConfirm(false)}
      />

      {/* Withdraw Modal */}
      <ModalDialog
        isOpen={showWithdrawModal}
        title="Withdraw Quotation"
        subtitle="Withdrawing this quotation will permanently retract your bid from evaluation."
        titleClassName="text-danger"
        onClose={() => setShowWithdrawModal(false)}
        closeDisabled={withdrawing}
      >
        <form onSubmit={handleWithdraw}>
          <div className="mb-3">
            <label htmlFor="withdraw-reason-input" className="form-label-px">
              Withdrawal Reason *
            </label>
            <textarea
              id="withdraw-reason-input"
              rows={3}
              className="form-control-px"
              required
              placeholder="State reason for bid retraction..."
              value={withdrawReason}
              onChange={(e) => setWithdrawReason(e.target.value)}
            />
          </div>
          <div className="d-flex justify-content-end gap-2 pt-2 border-top">
            <button
              type="button"
              className="btn-px btn-px-sm btn-px-secondary"
              onClick={() => setShowWithdrawModal(false)}
              disabled={withdrawing}
            >
              Cancel
            </button>
            <button
              type="submit"
              className="btn-px btn-px-sm btn-px-danger"
              disabled={withdrawing || !withdrawReason.trim()}
            >
              {withdrawing ? 'Withdrawing...' : 'Confirm Withdrawal'}
            </button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
