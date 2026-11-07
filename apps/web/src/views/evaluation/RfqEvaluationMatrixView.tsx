import React, { useState, useEffect, useCallback } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import {
  evaluationApi,
  QuotationComparisonMatrix,
  BidSummaryComparison,
  AwardResponse,
} from '../../api/evaluationApi';
import { StatusBadge } from '../../components/common/StatusBadge';
import {
  ArrowLeft,
  Award,
  Star,
  CheckCircle,
  AlertTriangle,
  TrendingDown,
  XCircle,
} from 'lucide-react';

export const RfqEvaluationMatrixView: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { hasRole } = useAuth();
  const isAdmin = hasRole('ADMINISTRATOR');
  const canScore = hasRole('ADMINISTRATOR') || hasRole('APPROVER');

  const [matrix, setMatrix] = useState<QuotationComparisonMatrix | null>(null);
  const [existingAward, setExistingAward] = useState<AwardResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);

  // Scoring Modal State
  const [showScoreModal, setShowScoreModal] = useState(false);
  const [scoringBid, setScoringBid] = useState<BidSummaryComparison | null>(null);
  const [techScore, setTechScore] = useState<number>(80);
  const [commScore, setCommScore] = useState<number>(80);
  const [delScore, setDelScore] = useState<number>(80);
  const [qualScore, setQualScore] = useState<number>(80);
  const [evalComments, setEvalComments] = useState('');
  const [savingScore, setSavingScore] = useState(false);

  // Award Modal State
  const [showAwardModal, setShowAwardModal] = useState(false);
  const [selectedQuoteId, setSelectedQuoteId] = useState<string>('');
  const [isNoAward, setIsNoAward] = useState(false);
  const [decisionRationale, setDecisionRationale] = useState('');
  const [nonLowestJustification, setNonLowestJustification] = useState('');
  const [authorizingAward, setAuthorizingAward] = useState(false);

  const loadData = useCallback(async () => {
    if (!id) return;
    try {
      setLoading(true);
      setError(null);
      const data = await evaluationApi.getMatrix(id);
      setMatrix(data);

      try {
        const award = await evaluationApi.getAward(id);
        setExistingAward(award);
      } catch {
        // No award yet
      }
    } catch (err: any) {
      setError(err?.message || 'Failed to load evaluation comparison matrix');
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const openScoreModal = (bid: BidSummaryComparison) => {
    setScoringBid(bid);
    setTechScore(80);
    setCommScore(80);
    setDelScore(80);
    setQualScore(80);
    setEvalComments('');
    setShowScoreModal(true);
  };

  const handleSaveScore = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id || !scoringBid) return;

    try {
      setSavingScore(true);
      setError(null);
      await evaluationApi.scoreQuotation(id, {
        quotationId: scoringBid.quotationId,
        technicalScore: Number(techScore),
        commercialScore: Number(commScore),
        deliveryScore: Number(delScore),
        qualityScore: Number(qualScore),
        evaluatorComments: evalComments.trim() || undefined,
      });

      setShowScoreModal(false);
      setActionSuccess(`Evaluation score recorded for ${scoringBid.vendorName}`);
      loadData();
    } catch (err: any) {
      setError(err?.message || 'Failed to submit score');
    } finally {
      setSavingScore(false);
    }
  };

  const handleAuthorizeAward = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id) return;

    try {
      setAuthorizingAward(true);
      setError(null);

      const res = await evaluationApi.authorizeAward(id, {
        awardType: isNoAward ? 'NO_AWARD' : 'FULL_AWARD',
        quotationId: isNoAward ? undefined : selectedQuoteId,
        decisionRationale: decisionRationale.trim(),
        nonLowestJustification: isNoAward ? undefined : nonLowestJustification.trim(),
      });

      setExistingAward(res);
      setShowAwardModal(false);
      setActionSuccess(
        isNoAward
          ? 'Sourcing event resolved with NO_AWARD outcome.'
          : `Award authorized to ${res.vendorName}!`
      );
      loadData();
    } catch (err: any) {
      setError(err?.message || 'Failed to authorize award');
    } finally {
      setAuthorizingAward(false);
    }
  };

  const selectedBid = matrix?.bids.find((b) => b.quotationId === selectedQuoteId);
  const requiresJustification = !isNoAward && selectedBid && !selectedBid.isLowestPrice;

  // Live Composite Score Preview
  const previewComposite = (
    Number(commScore) * 0.4 +
    Number(techScore) * 0.3 +
    Number(delScore) * 0.2 +
    Number(qualScore) * 0.1
  ).toFixed(2);

  if (loading) {
    return (
      <div className="p-4 text-center">
        <div className="spinner-border text-primary" role="status" />
        <p className="mt-2 text-muted">Analyzing quotation bids and exchange rates...</p>
      </div>
    );
  }

  if (!matrix) {
    return (
      <div className="container-fluid py-4">
        <div className="alert alert-warning">No evaluation data available.</div>
      </div>
    );
  }

  return (
    <div className="container-fluid py-4">
      {/* Header */}
      <div className="d-flex align-items-center justify-content-between mb-4">
        <div className="d-flex align-items-center gap-3">
          <Link
            to={`/rfqs/${matrix.rfqId}`}
            className="btn btn-outline-secondary btn-sm d-flex align-items-center gap-1"
          >
            <ArrowLeft size={16} /> Back to RFQ
          </Link>
          <div>
            <div className="d-flex align-items-center gap-2">
              <h2 className="mb-0 fw-bold">Evaluation & Scoring Matrix</h2>
              <StatusBadge status={matrix.status} />
              <span className="badge bg-light text-dark border">
                Base: {matrix.baseCurrency}
              </span>
            </div>
            <p className="text-muted small mb-0 mt-1">
              RFQ <strong>{matrix.rfqNumber}</strong>: {matrix.title}
            </p>
          </div>
        </div>

        {/* Award Button */}
        {isAdmin && !existingAward && (
          <div className="d-flex gap-2">
            <button
              type="button"
              className="btn btn-primary d-flex align-items-center gap-2"
              onClick={() => {
                const topBid = matrix.bids[0];
                if (topBid) setSelectedQuoteId(topBid.quotationId);
                setIsNoAward(false);
                setShowAwardModal(true);
              }}
            >
              <Award size={18} /> Authorize Sourcing Award
            </button>
            <button
              type="button"
              className="btn btn-outline-danger d-flex align-items-center gap-2"
              onClick={() => {
                setIsNoAward(true);
                setShowAwardModal(true);
              }}
            >
              <XCircle size={18} /> No-Award Resolution
            </button>
          </div>
        )}
      </div>

      {error && (
        <div className="alert alert-danger alert-dismissible fade show" role="alert">
          <AlertTriangle size={18} className="me-2" />
          {error}
          <button type="button" className="btn-close" onClick={() => setError(null)} />
        </div>
      )}

      {actionSuccess && (
        <div className="alert alert-success alert-dismissible fade show" role="alert">
          <CheckCircle size={18} className="me-2" />
          {actionSuccess}
          <button type="button" className="btn-close" onClick={() => setActionSuccess(null)} />
        </div>
      )}

      {/* Existing Award Banner */}
      {existingAward && (
        <div
          className={`alert ${
            existingAward.awardType === 'NO_AWARD' ? 'alert-warning' : 'alert-success'
          } shadow-sm border mb-4`}
        >
          <div className="d-flex align-items-start justify-content-between">
            <div>
              <h5 className="fw-bold mb-1 d-flex align-items-center gap-2">
                <Award size={20} />
                {existingAward.awardType === 'NO_AWARD'
                  ? 'RFQ Closed with No-Award'
                  : `Award Authorized to ${existingAward.vendorName}`}
              </h5>
              <p className="small mb-2">
                <strong>Decision Rationale:</strong> {existingAward.decisionRationale}
              </p>
              {existingAward.nonLowestJustification && (
                <p className="small mb-2 text-dark">
                  <strong>Non-Lowest Price Justification:</strong>{' '}
                  {existingAward.nonLowestJustification}
                </p>
              )}
              <div className="small text-muted">
                Authorized by {existingAward.authorizedByName} on{' '}
                {new Date(existingAward.authorizedAt).toLocaleString()}
              </div>
            </div>
            {existingAward.awardedAmount && (
              <div className="text-end">
                <div className="text-muted small">Awarded Value</div>
                <div className="fs-4 fw-bold text-success">
                  ${Number(existingAward.awardedAmount).toFixed(2)} {existingAward.currency}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Section 1: Ranked Bids Summary */}
      <div className="card shadow-sm border-0 mb-4">
        <div className="card-header bg-white py-3 border-bottom d-flex align-items-center justify-content-between">
          <div>
            <h5 className="card-title mb-0 fw-semibold">Commercial & Technical Bid Rankings</h5>
            <p className="text-muted small mb-0">
              Normalized comparison across all submitted proposals with composite scoring.
            </p>
          </div>
          <span className="badge bg-light text-dark">{matrix.bids.length} Proposals</span>
        </div>
        <div className="table-responsive">
          <table className="table table-hover align-middle mb-0">
            <thead className="table-light small text-uppercase">
              <tr>
                <th style={{ width: '60px' }}>Rank</th>
                <th>Vendor Organization</th>
                <th>Quote Ref</th>
                <th>Currency & Raw Total</th>
                <th className="text-end">Normalized Total ({matrix.baseCurrency})</th>
                <th className="text-center" style={{ width: '130px' }}>Composite Score</th>
                <th>Status</th>
                <th className="text-end" style={{ width: '120px' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {matrix.bids.length === 0 ? (
                <tr>
                  <td colSpan={8} className="text-center py-4 text-muted">
                    No submitted quotations available for evaluation.
                  </td>
                </tr>
              ) : (
                matrix.bids.map((b) => (
                  <tr key={b.quotationId} className={b.status === 'AWARDED' ? 'table-success' : ''}>
                    <td>
                      <span
                        className={`badge ${
                          b.rank === 1 ? 'bg-primary' : 'bg-secondary'
                        } rounded-circle p-2`}
                      >
                        #{b.rank}
                      </span>
                    </td>
                    <td>
                      <div className="fw-bold text-dark">{b.vendorName}</div>
                      {b.isLowestPrice && (
                        <span className="badge bg-success-subtle text-success border border-success small d-inline-flex align-items-center gap-1 mt-1">
                          <TrendingDown size={12} /> Lowest Price
                        </span>
                      )}
                    </td>
                    <td>
                      <Link to={`/quotations/${b.quotationId}`} className="fw-semibold">
                        {b.quotationNumber}
                      </Link>
                    </td>
                    <td>
                      <span className="text-muted small">{b.bidCurrency} </span>
                      {Number(b.rawTotalAmount).toFixed(2)}
                      {b.exchangeRateUsed !== 1 && (
                        <div className="small text-muted">
                          (Rate: {Number(b.exchangeRateUsed).toFixed(4)})
                        </div>
                      )}
                    </td>
                    <td className="text-end fw-bold fs-6">
                      ${Number(b.normalizedTotalAmount).toFixed(2)}
                    </td>
                    <td className="text-center">
                      <div className="d-flex align-items-center justify-content-center gap-1">
                        <Star size={14} className="text-warning fill-warning" />
                        <span className="fw-bold">{Number(b.compositeScore).toFixed(1)}</span>
                        <span className="text-muted small">/100</span>
                      </div>
                    </td>
                    <td>
                      <StatusBadge status={b.status} />
                    </td>
                    <td className="text-end">
                      {canScore && !existingAward && (
                        <button
                          type="button"
                          className="btn btn-sm btn-outline-primary"
                          onClick={() => openScoreModal(b)}
                        >
                          Score Bid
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

      {/* Section 2: Line-by-Line Normalization */}
      <div className="card shadow-sm border-0 mb-4">
        <div className="card-header bg-white py-3 border-bottom">
          <h5 className="card-title mb-0 fw-semibold">Line-by-Line Item Price Comparison</h5>
          <p className="text-muted small mb-0">
            Direct comparison of vendor pricing, lead time, and specifications normalized to {matrix.baseCurrency}.
          </p>
        </div>
        <div className="table-responsive">
          <table className="table table-bordered table-hover align-middle mb-0">
            <thead className="table-light small text-uppercase">
              <tr>
                <th style={{ width: '40px' }}>#</th>
                <th style={{ width: '25%' }}>RFQ Line Item</th>
                <th style={{ width: '90px' }}>Quantity</th>
                <th style={{ width: '110px' }}>Target Price</th>
                {matrix.bids.map((b) => (
                  <th key={b.quotationId} className="text-center">
                    <div>{b.vendorName}</div>
                    <div className="small text-muted fw-normal">{b.quotationNumber}</div>
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {matrix.lines.map((line) => (
                <tr key={line.rfqLineId}>
                  <td className="fw-bold text-muted">{line.lineNumber}</td>
                  <td>
                    <div className="fw-semibold text-dark">{line.description}</div>
                  </td>
                  <td>
                    <span className="badge bg-light text-dark">
                      {line.quantity} {line.unitOfMeasure}
                    </span>
                  </td>
                  <td>
                    {line.targetUnitPrice ? `$${Number(line.targetUnitPrice).toFixed(2)}` : '-'}
                  </td>
                  {matrix.bids.map((b) => {
                    const quoteLine = line.vendorQuotes[b.quotationId];
                    if (!quoteLine) {
                      return (
                        <td key={b.quotationId} className="text-center text-muted small">
                          Not quoted
                        </td>
                      );
                    }
                    return (
                      <td key={b.quotationId}>
                        <div className="d-flex justify-content-between">
                          <span className="small text-muted">Unit:</span>
                          <span className="fw-semibold">
                            ${Number(quoteLine.normalizedUnitPrice).toFixed(2)}
                          </span>
                        </div>
                        <div className="d-flex justify-content-between">
                          <span className="small text-muted">Total:</span>
                          <span className="fw-bold text-dark">
                            ${Number(quoteLine.normalizedLineTotal).toFixed(2)}
                          </span>
                        </div>
                        {quoteLine.leadTimeDays && (
                          <div className="small text-muted mt-1">
                            Lead time: {quoteLine.leadTimeDays}d
                          </div>
                        )}
                        {(quoteLine.partNumber || quoteLine.manufacturer) && (
                          <div className="small text-muted">
                            {quoteLine.manufacturer} {quoteLine.partNumber}
                          </div>
                        )}
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Score Modal */}
      {showScoreModal && scoringBid && (
        <div className="modal show d-block" tabIndex={-1} style={{ background: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog">
            <div className="modal-content">
              <form onSubmit={handleSaveScore}>
                <div className="modal-header">
                  <h5 className="modal-title fw-bold">Score Proposal: {scoringBid.vendorName}</h5>
                  <button
                    type="button"
                    className="btn-close"
                    onClick={() => setShowScoreModal(false)}
                  />
                </div>
                <div className="modal-body">
                  <p className="small text-muted mb-3">
                    Weighted scoring: Commercial (40%), Technical (30%), Delivery (20%), Quality (10%).
                  </p>

                  <div className="row g-3 mb-3">
                    <div className="col-6">
                      <label className="form-label small fw-semibold">
                        Commercial / Price (40%)
                      </label>
                      <input
                        type="number"
                        min="0"
                        max="100"
                        className="form-control"
                        value={commScore}
                        onChange={(e) => setCommScore(parseFloat(e.target.value) || 0)}
                        required
                      />
                    </div>
                    <div className="col-6">
                      <label className="form-label small fw-semibold">
                        Technical Capability (30%)
                      </label>
                      <input
                        type="number"
                        min="0"
                        max="100"
                        className="form-control"
                        value={techScore}
                        onChange={(e) => setTechScore(parseFloat(e.target.value) || 0)}
                        required
                      />
                    </div>
                    <div className="col-6">
                      <label className="form-label small fw-semibold">
                        Delivery & SLA (20%)
                      </label>
                      <input
                        type="number"
                        min="0"
                        max="100"
                        className="form-control"
                        value={delScore}
                        onChange={(e) => setDelScore(parseFloat(e.target.value) || 0)}
                        required
                      />
                    </div>
                    <div className="col-6">
                      <label className="form-label small fw-semibold">
                        Quality & Warranty (10%)
                      </label>
                      <input
                        type="number"
                        min="0"
                        max="100"
                        className="form-control"
                        value={qualScore}
                        onChange={(e) => setQualScore(parseFloat(e.target.value) || 0)}
                        required
                      />
                    </div>
                  </div>

                  <div className="alert alert-info py-2 d-flex justify-content-between align-items-center mb-3">
                    <span className="small fw-semibold">Projected Composite Score:</span>
                    <span className="fs-5 fw-bold text-primary">{previewComposite} / 100</span>
                  </div>

                  <div className="mb-3">
                    <label className="form-label small fw-semibold">Evaluator Remarks</label>
                    <textarea
                      rows={3}
                      className="form-control"
                      placeholder="Technical merits, risk observations, or commercial notes..."
                      value={evalComments}
                      onChange={(e) => setEvalComments(e.target.value)}
                    />
                  </div>
                </div>
                <div className="modal-footer">
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => setShowScoreModal(false)}
                  >
                    Cancel
                  </button>
                  <button type="submit" className="btn btn-primary" disabled={savingScore}>
                    {savingScore ? 'Saving Score...' : 'Submit Evaluation Score'}
                  </button>
                </div>
              </form>
            </div>
          </div>
        </div>
      )}

      {/* Award Modal */}
      {showAwardModal && (
        <div className="modal show d-block" tabIndex={-1} style={{ background: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog modal-lg">
            <div className="modal-content">
              <form onSubmit={handleAuthorizeAward}>
                <div className="modal-header">
                  <h5 className="modal-title fw-bold">
                    {isNoAward ? 'Authorize No-Award Outcome' : 'Authorize Final Sourcing Award'}
                  </h5>
                  <button
                    type="button"
                    className="btn-close"
                    onClick={() => setShowAwardModal(false)}
                  />
                </div>
                <div className="modal-body">
                  {!isNoAward && (
                    <div className="mb-3">
                      <label className="form-label small fw-semibold">Select Winning Quotation</label>
                      <select
                        className="form-select"
                        value={selectedQuoteId}
                        onChange={(e) => setSelectedQuoteId(e.target.value)}
                        required
                      >
                        {matrix.bids.map((b) => (
                          <option key={b.quotationId} value={b.quotationId}>
                            #{b.rank} - {b.vendorName} ({b.quotationNumber}) - $
                            {Number(b.normalizedTotalAmount).toFixed(2)} {matrix.baseCurrency}
                            {b.isLowestPrice ? ' [Lowest Price]' : ''} (Score: {b.compositeScore})
                          </option>
                        ))}
                      </select>
                    </div>
                  )}

                  {requiresJustification && (
                    <div className="alert alert-warning">
                      <h6 className="fw-bold mb-1 d-flex align-items-center gap-1">
                        <AlertTriangle size={16} /> Non-Lowest Price Bid Selected
                      </h6>
                      <p className="small mb-2">
                        You have selected a proposal that is not the lowest price. A mandatory
                        commercial and technical justification is required by procurement governance
                        rules (FR-EVL-007).
                      </p>
                      <label className="form-label small fw-semibold">
                        Non-Lowest Price Justification *
                      </label>
                      <textarea
                        rows={3}
                        className="form-control"
                        required
                        placeholder="Detail the technical superiority, warranty terms, SLA, or total cost of ownership justification..."
                        value={nonLowestJustification}
                        onChange={(e) => setNonLowestJustification(e.target.value)}
                      />
                    </div>
                  )}

                  <div className="mb-3">
                    <label className="form-label small fw-semibold">
                      Decision Rationale & Executive Summary *
                    </label>
                    <textarea
                      rows={3}
                      className="form-control"
                      required
                      placeholder="Formal statement of evaluation decision for audit and contract issuance..."
                      value={decisionRationale}
                      onChange={(e) => setDecisionRationale(e.target.value)}
                    />
                  </div>
                </div>
                <div className="modal-footer">
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => setShowAwardModal(false)}
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    className={`btn ${isNoAward ? 'btn-danger' : 'btn-success'}`}
                    disabled={authorizingAward || !decisionRationale.trim()}
                  >
                    {authorizingAward
                      ? 'Authorizing...'
                      : isNoAward
                      ? 'Confirm No-Award Resolution'
                      : 'Authorize Sourcing Award'}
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
