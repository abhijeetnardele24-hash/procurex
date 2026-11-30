import React, { useState, useEffect, useCallback } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import {
  performanceApi,
  VendorTrends,
  VendorScorecard,
  CreateReviewPayload,
  RatingTier,
} from '../../api/performanceApi';
import { ModalDialog } from '../../components/common/ModalDialog';
import {
  ArrowLeft,
  CheckCircle,
  AlertTriangle,
  TrendingUp,
  Plus,
} from 'lucide-react';

export const VendorScorecardView: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { hasRole } = useAuth();
  const isAdmin = hasRole('ADMINISTRATOR');
  const isVendor = hasRole('VENDOR_USER') && !isAdmin;

  const [trends, setTrends] = useState<VendorTrends | null>(null);
  const [scorecards, setScorecards] = useState<VendorScorecard[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);

  // Review Modal State (Admin)
  const [showReviewModal, setShowReviewModal] = useState(false);
  const [reviewPeriod, setReviewPeriod] = useState('2026-Q1');
  const [timeliness, setTimeliness] = useState<number>(85);
  const [quality, setQuality] = useState<number>(90);
  const [commercial, setCommercial] = useState<number>(80);
  const [support, setSupport] = useState<number>(85);
  const [compliance, setCompliance] = useState<number>(95);
  const [internalNotes, setInternalNotes] = useState('');
  const [vendorFeedback, setVendorFeedback] = useState('');
  const [submittingReview, setSubmittingReview] = useState(false);

  const loadData = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);

      if (isVendor || !id) {
        // Vendor viewing their own scorecard
        const myCards = await performanceApi.getMyScorecards();
        setScorecards(myCards);
        if (myCards.length > 0) {
          const sum = myCards.reduce((acc, c) => acc + Number(c.overallScore), 0);
          const avg = sum / myCards.length;
          setTrends({
            vendorId: myCards[0].vendorId,
            vendorName: myCards[0].vendorName,
            averageOverallScore: avg,
            currentRatingTier: myCards[0].ratingTier,
            totalReviewsCount: myCards.length,
            historicalReviews: myCards,
          });
        }
      } else {
        // Internal staff viewing vendor trends
        const data = await performanceApi.getTrends(id);
        setTrends(data);
        setScorecards(data.historicalReviews);
      }
    } catch (err: any) {
      setError(err?.message || 'Failed to load vendor performance data');
    } finally {
      setLoading(false);
    }
  }, [id, isVendor]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleCreateReview = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id) return;

    try {
      setSubmittingReview(true);
      setError(null);

      const payload: CreateReviewPayload = {
        vendorId: id,
        reviewPeriod: reviewPeriod.trim(),
        timelinessScore: Number(timeliness),
        qualityScore: Number(quality),
        commercialScore: Number(commercial),
        supportScore: Number(support),
        complianceScore: Number(compliance),
        internalNotes: internalNotes.trim() || undefined,
        vendorFeedback: vendorFeedback.trim() || undefined,
      };

      const review = await performanceApi.createReview(id, payload);
      // Auto publish for review cycle completion
      await performanceApi.publishReview(id, review.id);

      setShowReviewModal(false);
      setActionSuccess(`Performance review published for period ${reviewPeriod}`);
      loadData();
    } catch (err: any) {
      setError(err?.message || 'Failed to submit review');
    } finally {
      setSubmittingReview(false);
    }
  };

  const calculatedOverall = (
    Number(timeliness) * 0.25 +
    Number(quality) * 0.25 +
    Number(commercial) * 0.2 +
    Number(support) * 0.15 +
    Number(compliance) * 0.15
  ).toFixed(2);

  const getTierBadge = (tier: RatingTier) => {
    switch (tier) {
      case 'EXEMPLARY':
        return <span className="badge bg-success fs-6">Exemplary Tier</span>;
      case 'PREFERRED':
        return <span className="badge bg-primary fs-6">Preferred Tier</span>;
      case 'SATISFACTORY':
        return <span className="badge bg-info text-dark fs-6">Satisfactory Tier</span>;
      case 'CONDITIONAL':
        return <span className="badge bg-warning text-dark fs-6">Conditional Tier</span>;
      default:
        return <span className="badge bg-danger fs-6">Unsatisfactory Tier</span>;
    }
  };

  if (loading) {
    return (
      <div className="p-5 text-center">
        <div className="spinner-border text-primary" role="status" />
        <p className="mt-2 text-muted">Loading vendor performance scorecard...</p>
      </div>
    );
  }

  const latestCard = scorecards[0];

  return (
    <div className="container-fluid py-4">
      {/* Header */}
      <div className="d-flex flex-wrap align-items-start align-items-md-center justify-content-between gap-3 mb-4">
        <div className="d-flex flex-wrap align-items-center gap-3">
          <Link
            to={isVendor ? '/vendors/me' : id ? `/vendors/${id}` : '/vendors'}
            className="btn btn-outline-secondary btn-sm d-flex align-items-center gap-1"
          >
            <ArrowLeft size={16} /> {isVendor ? 'Back to Vendor Profile' : 'Back to Vendor'}
          </Link>
          <div>
            <div className="d-flex align-items-center gap-2">
              <h2 className="mb-0 fw-bold">
                {trends ? `${trends.vendorName} Performance Scorecard` : 'Vendor Performance Scorecard'}
              </h2>
              {trends && getTierBadge(trends.currentRatingTier)}
            </div>
            <p className="text-muted small mb-0 mt-1">
              Multi-dimensional evaluation covering timeliness, quality, SLA, and compliance standards.
            </p>
          </div>
        </div>

        {isAdmin && id && (
          <button
            type="button"
            className="btn btn-primary d-flex align-items-center gap-2"
            onClick={() => setShowReviewModal(true)}
          >
            <Plus size={16} /> Conduct Review
          </button>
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

      {/* Top Level Score Metric Cards */}
      <div className="row g-4 mb-4">
        <div className="col-md-4">
          <div className="card shadow-sm border-0 p-4 text-center">
            <span className="text-muted small text-uppercase fw-semibold">
              Rolling Overall Rating
            </span>
            <div className="display-4 fw-bold text-primary my-2">
              {trends ? Number(trends.averageOverallScore).toFixed(1) : 'N/A'}
              <span className="fs-5 text-muted">/100</span>
            </div>
            <span className="small text-muted">
              Aggregated across {trends?.totalReviewsCount || 0} performance cycles
            </span>
          </div>
        </div>

        <div className="col-md-8">
          <div className="card shadow-sm border-0 p-4">
            <h5 className="card-title fw-semibold mb-3 d-flex align-items-center gap-2">
              <TrendingUp size={18} className="text-primary" /> Key Evaluation Dimensions
            </h5>
            <div className="row g-3">
              {[
                { label: 'Delivery Timeliness (25%)', val: latestCard?.timelinessScore },
                { label: 'Quality & Defect Rate (25%)', val: latestCard?.qualityScore },
                { label: 'Commercial Competitiveness (20%)', val: latestCard?.commercialScore },
                { label: 'SLA & Customer Support (15%)', val: latestCard?.supportScore },
                { label: 'Regulatory & ESG Compliance (15%)', val: latestCard?.complianceScore },
              ].map((crit, idx) => {
                const hasValue = crit.val !== undefined && crit.val !== null;
                const numericVal = hasValue ? Number(crit.val) : 0;
                return (
                  <div key={idx} className="col-md-6">
                    <div className="d-flex justify-content-between small fw-semibold mb-1">
                      <span>{crit.label}</span>
                      <span className="text-primary">{hasValue ? `${crit.val} / 100` : 'N/A'}</span>
                    </div>
                    <div className="progress" style={{ height: '8px' }}>
                      <div
                        className="progress-bar bg-primary"
                        role="progressbar"
                        style={{ width: `${numericVal}%` }}
                      />
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      </div>

      {/* Historical Reviews Table */}
      <div className="card shadow-sm border-0">
        <div className="card-header bg-white py-3 border-bottom">
          <h5 className="card-title mb-0 fw-semibold">Historical Review Periods</h5>
        </div>
        <div className="table-responsive">
          <table className="table table-hover align-middle mb-0">
            <thead className="table-light small text-uppercase">
              <tr>
                <th>Review Period</th>
                <th>Rating Tier</th>
                <th className="text-center">Overall Score</th>
                <th>Timeliness</th>
                <th>Quality</th>
                <th>Commercial</th>
                <th>Support</th>
                <th>Compliance</th>
                <th>Feedback Notes</th>
                <th>Published Date</th>
              </tr>
            </thead>
            <tbody>
              {scorecards.length === 0 ? (
                <tr>
                  <td colSpan={10} className="text-center py-4 text-muted">
                    No published performance scorecards available.
                  </td>
                </tr>
              ) : (
                scorecards.map((sc) => (
                  <tr key={sc.id}>
                    <td>
                      <span className="fw-bold">{sc.reviewPeriod}</span>
                    </td>
                    <td>{getTierBadge(sc.ratingTier)}</td>
                    <td className="text-center fw-bold fs-6">
                      {Number(sc.overallScore).toFixed(1)}
                    </td>
                    <td>{sc.timelinessScore}</td>
                    <td>{sc.qualityScore}</td>
                    <td>{sc.commercialScore}</td>
                    <td>{sc.supportScore}</td>
                    <td>{sc.complianceScore}</td>
                    <td className="small text-muted">{sc.vendorFeedback || '-'}</td>
                    <td className="small text-muted">
                      {sc.publishedAt ? new Date(sc.publishedAt).toLocaleDateString() : 'Draft'}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Conduct Review Modal (Admin) */}
      <ModalDialog
        isOpen={showReviewModal}
        title="Conduct Vendor Performance Review"
        onClose={() => setShowReviewModal(false)}
        closeDisabled={submittingReview}
        maxWidth="720px"
      >
        <form onSubmit={handleCreateReview}>
          <div className="mb-3">
            <label htmlFor="sc-review-period" className="form-label-px">Review Period *</label>
            <input
              id="sc-review-period"
              type="text"
              className="form-control-px"
              required
              placeholder="e.g. 2026-Q1, Annual 2026"
              value={reviewPeriod}
              onChange={(e) => setReviewPeriod(e.target.value)}
            />
          </div>

          <h6 className="fw-bold mb-2">Standardized Evaluation Criteria (0 - 100)</h6>
          <div className="row g-3 mb-3">
            <div className="col-md-6">
              <label htmlFor="sc-timeliness" className="form-label-px">
                Delivery Timeliness (25%) *
              </label>
              <input
                id="sc-timeliness"
                type="number"
                min="0"
                max="100"
                className="form-control-px tabular-nums"
                required
                value={timeliness}
                onChange={(e) => setTimeliness(parseFloat(e.target.value) || 0)}
              />
            </div>
            <div className="col-md-6">
              <label htmlFor="sc-quality" className="form-label-px">
                Quality & Defect Rate (25%) *
              </label>
              <input
                id="sc-quality"
                type="number"
                min="0"
                max="100"
                className="form-control-px tabular-nums"
                required
                value={quality}
                onChange={(e) => setQuality(parseFloat(e.target.value) || 0)}
              />
            </div>
            <div className="col-md-4">
              <label htmlFor="sc-commercial" className="form-label-px">
                Commercial Competitiveness (20%) *
              </label>
              <input
                id="sc-commercial"
                type="number"
                min="0"
                max="100"
                className="form-control-px tabular-nums"
                required
                value={commercial}
                onChange={(e) => setCommercial(parseFloat(e.target.value) || 0)}
              />
            </div>
            <div className="col-md-4">
              <label htmlFor="sc-support" className="form-label-px">
                Customer Support & SLA (15%) *
              </label>
              <input
                id="sc-support"
                type="number"
                min="0"
                max="100"
                className="form-control-px tabular-nums"
                required
                value={support}
                onChange={(e) => setSupport(parseFloat(e.target.value) || 0)}
              />
            </div>
            <div className="col-md-4">
              <label htmlFor="sc-compliance" className="form-label-px">
                Compliance & ESG (15%) *
              </label>
              <input
                id="sc-compliance"
                type="number"
                min="0"
                max="100"
                className="form-control-px tabular-nums"
                required
                value={compliance}
                onChange={(e) => setCompliance(parseFloat(e.target.value) || 0)}
              />
            </div>
          </div>

          <div className="alert-px alert-px-info py-2 px-3 d-flex justify-content-between align-items-center mb-3">
            <span className="small fw-semibold">Calculated Composite Score:</span>
            <span className="fs-5 fw-bold text-primary tabular-nums">{calculatedOverall} / 100</span>
          </div>

          <div className="mb-3">
            <label htmlFor="sc-internal-notes" className="form-label-px">
              Internal Confidential Reviewer Notes
            </label>
            <textarea
              id="sc-internal-notes"
              rows={2}
              className="form-control-px"
              placeholder="Confidential risk assessment and vendor relationship notes (never shared with vendor)..."
              value={internalNotes}
              onChange={(e) => setInternalNotes(e.target.value)}
            />
          </div>

          <div className="mb-3">
            <label htmlFor="sc-vendor-feedback" className="form-label-px">
              Vendor Feedback & Guidance (Visible to Supplier)
            </label>
            <textarea
              id="sc-vendor-feedback"
              rows={2}
              className="form-control-px"
              placeholder="Constructive feedback released to supplier on scorecard..."
              value={vendorFeedback}
              onChange={(e) => setVendorFeedback(e.target.value)}
            />
          </div>

          <div className="d-flex justify-content-end gap-2 pt-2 border-top">
            <button
              type="button"
              className="btn-px btn-px-sm btn-px-secondary"
              onClick={() => setShowReviewModal(false)}
              disabled={submittingReview}
            >
              Cancel
            </button>
            <button
              type="submit"
              className="btn-px btn-px-sm btn-px-primary"
              disabled={submittingReview}
            >
              {submittingReview ? 'Publishing...' : 'Publish Scorecard'}
            </button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
