import React, { useState, useEffect } from 'react';
import { useParams, Link } from 'react-router-dom';
import { requisitionApi } from '../../api/requisitionApi';
import { approvalApi } from '../../api/approvalApi';
import { documentApi } from '../../api/documentApi';
import { Requisition, ApprovalTimeline as ApprovalTimelineType, DocumentAttachment, PendingApprovalTask } from '../../types';
import { ControlStrip } from '../../components/layout/ControlStrip';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ApprovalTimeline } from '../../components/requisition/ApprovalTimeline';
import { useAuth } from '../../context/AuthContext';
import {
  FileText,
  Upload,
  Download,
  AlertTriangle,
  XCircle,
  Edit,
  CornerDownLeft,
  CheckCircle,
  FileCheck,
} from 'lucide-react';

export const RequisitionDetailView: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { user } = useAuth();

  const [requisition, setRequisition] = useState<Requisition | null>(null);
  const [timeline, setTimeline] = useState<ApprovalTimelineType | null>(null);
  const [documents, setDocuments] = useState<DocumentAttachment[]>([]);
  const [pendingTasks, setPendingTasks] = useState<PendingApprovalTask[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [timelineLoading, setTimelineLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  // Cancellation modal states
  const [cancelModalOpen, setCancelModalOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState('');

  // Decision modal states
  const [decisionModalOpen, setDecisionModalOpen] = useState(false);
  const [decisionType, setDecisionType] = useState<'APPROVE' | 'REJECT' | 'RETURN'>('APPROVE');
  const [decisionComment, setDecisionComment] = useState('');
  const [activeTaskId, setActiveTaskId] = useState<string | null>(null);

  // Attachment upload state
  const [uploadingFile, setUploadingFile] = useState(false);
  const [uploadError, setUploadError] = useState<string | null>(null);

  const loadData = async () => {
    if (!id) return;
    setLoading(true);
    setError(null);
    try {
      const req = await requisitionApi.getById(id);
      setRequisition(req);

      // Load documents
      documentApi.listDocuments('REQUISITION', id).then(setDocuments).catch(() => {});

      // Load pending tasks for decision check
      approvalApi.getPendingTasks().then((tasks) => {
        const matching = tasks.filter((t) => t.requisitionId === id);
        setPendingTasks(matching);
        if (matching.length > 0) {
          setActiveTaskId(matching[0].taskId);
        }
      }).catch(() => {});

      // Load approval timeline
      setTimelineLoading(true);
      try {
        const tl = await approvalApi.getTimeline(id);
        setTimeline(tl);
      } catch {
        setTimeline(null);
      } finally {
        setTimelineLoading(false);
      }
    } catch (err: any) {
      setError(err.message || 'Failed to load requisition details');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [id]);

  const handleCancelRequisition = async () => {
    if (!id || !cancelReason.trim()) return;
    try {
      await requisitionApi.cancelRequisition(id, cancelReason);
      setCancelModalOpen(false);
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to cancel requisition');
    }
  };

  const handleRecordDecision = async () => {
    if (!activeTaskId) return;
    if ((decisionType === 'REJECT' || decisionType === 'RETURN') && !decisionComment.trim()) {
      setError('A mandatory comment is required for rejection or return');
      return;
    }

    try {
      await approvalApi.recordDecision(activeTaskId, decisionType, decisionComment);
      setDecisionModalOpen(false);
      setDecisionComment('');
      loadData();
    } catch (err: any) {
      setError(err.message || 'Failed to record decision');
    }
  };

  const handleFileUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !id) return;

    setUploadingFile(true);
    setUploadError(null);
    try {
      await documentApi.uploadDocument('REQUISITION', id, file);
      const docs = await documentApi.listDocuments('REQUISITION', id);
      setDocuments(docs);
    } catch (err: any) {
      setUploadError(err.message || 'File upload failed. Check file size (max 10MB) and format.');
    } finally {
      setUploadingFile(false);
      if (e.target) e.target.value = '';
    }
  };

  const handleDownload = async (docId: string) => {
    try {
      const res = await documentApi.createDownloadToken(docId);
      window.open(res.downloadUrl, '_blank');
    } catch {
      window.open(`/api/v1/documents/${docId}/download`, '_blank');
    }
  };

  if (loading) {
    return (
      <div className="p-5 text-center text-muted">
        <div className="spinner-border text-primary me-2" role="status" />
        Loading requisition details...
      </div>
    );
  }

  if (!requisition) {
    return (
      <div className="p-5 text-center">
        <h2 className="h5 text-danger mb-3">Requisition Not Found</h2>
        <Link to="/requisitions" className="btn btn-outline-primary">
          Back to Requisitions
        </Link>
      </div>
    );
  }

  const isRequester = user?.id === requisition.requesterId;
  const canEdit = (requisition.status === 'DRAFT' || requisition.status === 'RETURNED_FOR_CORRECTION') && isRequester;
  const canCancel = (requisition.status === 'DRAFT' || requisition.status === 'RETURNED_FOR_CORRECTION' || requisition.status === 'SUBMITTED');
  const hasPendingApprovalTask = pendingTasks.length > 0;

  return (
    <div>
      <ControlStrip
        title={requisition.requisitionNumber}
        subtitle={requisition.title}
        badge={<StatusBadge status={requisition.status} />}
        breadcrumbs={[
          { label: 'ProcureX', href: '/' },
          { label: 'Requisitions', href: '/requisitions' },
          { label: requisition.requisitionNumber },
        ]}
        actions={
          <div className="d-flex align-items-center gap-2">
            {canEdit && (
              <Link to={`/requisitions/${requisition.id}/edit`} className="btn btn-primary d-flex align-items-center gap-1">
                <Edit size={16} /> Edit Requisition
              </Link>
            )}
            {canCancel && (
              <button
                className="btn btn-outline-danger d-flex align-items-center gap-1"
                onClick={() => setCancelModalOpen(true)}
              >
                <XCircle size={16} /> Cancel Requisition
              </button>
            )}
            {hasPendingApprovalTask && (
              <button
                className="btn btn-success d-flex align-items-center gap-1"
                onClick={() => {
                  setDecisionType('APPROVE');
                  setDecisionModalOpen(true);
                }}
              >
                <CheckCircle size={16} /> Record Approval Decision
              </button>
            )}
          </div>
        }
      />

      <div className="container-fluid px-4 pb-5">
        {error && (
          <div className="alert alert-danger d-flex align-items-center gap-2 py-2 mb-4" role="alert">
            <AlertTriangle size={18} />
            <div>{error}</div>
          </div>
        )}

        {/* Returned for Correction Alert (FR-REQ-009) */}
        {requisition.status === 'RETURNED_FOR_CORRECTION' && requisition.returnComment && (
          <div className="alert alert-warning border-warning-subtle shadow-sm mb-4">
            <div className="d-flex align-items-center gap-2 fw-bold text-warning-emphasis mb-1">
              <CornerDownLeft size={18} /> Returned For Correction
            </div>
            <p className="mb-0 text-dark">
              <strong>Approver Remark:</strong> "{requisition.returnComment}"
            </p>
            <div className="mt-2 small text-muted">
              You may edit this draft and resubmit. Edits will invalidate previous approvals and trigger a fresh approval cycle (FR-APR-008).
            </div>
          </div>
        )}

        {/* Approver Action Bar (FR-APR-003, FR-APR-005) */}
        {hasPendingApprovalTask && (
          <div className="card border-primary mb-4 bg-primary-subtle shadow-sm">
            <div className="card-body p-3 d-flex align-items-center justify-content-between flex-wrap gap-2">
              <div>
                <span className="badge bg-primary text-white me-2">Action Required</span>
                <strong>You have a pending approval task for this requisition ({pendingTasks[0].stepName}).</strong>
              </div>
              <div className="d-flex align-items-center gap-2">
                <button
                  className="btn btn-sm btn-success fw-semibold"
                  onClick={() => {
                    setDecisionType('APPROVE');
                    setDecisionModalOpen(true);
                  }}
                >
                  Approve
                </button>
                <button
                  className="btn btn-sm btn-warning text-dark fw-semibold"
                  onClick={() => {
                    setDecisionType('RETURN');
                    setDecisionModalOpen(true);
                  }}
                >
                  Return for Correction
                </button>
                <button
                  className="btn btn-sm btn-danger fw-semibold"
                  onClick={() => {
                    setDecisionType('REJECT');
                    setDecisionModalOpen(true);
                  }}
                >
                  Reject
                </button>
              </div>
            </div>
          </div>
        )}

        <div className="row g-4 mb-4">
          {/* Header Summary */}
          <div className="col-12 col-lg-8">
            <div className="card border-0 shadow-sm p-4">
              <h2 className="h6 fw-bold text-dark mb-3">Requisition Information</h2>
              <div className="row g-3">
                <div className="col-6 col-md-4">
                  <div className="small text-muted">Department</div>
                  <div className="fw-semibold text-dark">{requisition.departmentName || 'Engineering'}</div>
                </div>
                <div className="col-6 col-md-4">
                  <div className="small text-muted">Required By Date</div>
                  <div className="fw-semibold text-dark">{requisition.requiredByDate}</div>
                </div>
                <div className="col-6 col-md-4">
                  <div className="small text-muted">Delivery Location</div>
                  <div className="fw-semibold text-dark">{requisition.locationName || 'Main Headquarters'}</div>
                </div>
                <div className="col-6 col-md-4">
                  <div className="small text-muted">Requisition Version</div>
                  <div className="fw-semibold text-dark">v{requisition.version}</div>
                </div>
                <div className="col-6 col-md-4">
                  <div className="small text-muted">Submission Date</div>
                  <div className="fw-semibold text-dark">
                    {requisition.submissionDate ? new Date(requisition.submissionDate).toLocaleDateString() : 'Not submitted'}
                  </div>
                </div>
                <div className="col-6 col-md-4">
                  <div className="small text-muted">Approved Date</div>
                  <div className="fw-semibold text-dark">
                    {requisition.approvedDate ? new Date(requisition.approvedDate).toLocaleDateString() : 'Pending'}
                  </div>
                </div>
                <div className="col-12">
                  <div className="small text-muted">Business Justification</div>
                  <div className="p-3 bg-light rounded text-dark mt-1" style={{ whiteSpace: 'pre-wrap' }}>
                    {requisition.justification}
                  </div>
                </div>
              </div>
            </div>
          </div>

          {/* Amount Card */}
          <div className="col-12 col-lg-4">
            <div className="card border-0 shadow-sm p-4 bg-light h-100 d-flex flex-column justify-content-between">
              <div>
                <div className="small text-muted text-uppercase fw-bold mb-1">Total Estimated Amount</div>
                <div className="fs-2 fw-bold font-monospace text-primary">
                  ${Number(requisition.totalAmount).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                </div>
                <div className="text-muted small mt-1">Currency: {requisition.currency}</div>
              </div>
              <div className="pt-3 border-top small text-muted">
                Line Items Count: <strong>{requisition.lines?.length || 0}</strong>
              </div>
            </div>
          </div>
        </div>

        {/* Line Items Specification Table */}
        <div className="card border-0 shadow-sm mb-4">
          <div className="card-header bg-white py-3">
            <h2 className="h6 mb-0 fw-bold">Line Items Specification</h2>
          </div>
          <div className="table-responsive">
            <table className="table table-hover align-middle mb-0" style={{ fontSize: '0.875rem' }}>
              <thead className="table-light text-uppercase small text-muted">
                <tr>
                  <th className="ps-4">#</th>
                  <th>Category</th>
                  <th>Description</th>
                  <th className="text-end">Quantity</th>
                  <th>Unit</th>
                  <th className="text-end">Est. Unit Price</th>
                  <th className="text-end pe-4">Line Total</th>
                </tr>
              </thead>
              <tbody>
                {requisition.lines?.map((line) => (
                  <tr key={line.lineNumber}>
                    <td className="ps-4 text-muted fw-bold">{line.lineNumber}</td>
                    <td className="text-secondary">{line.categoryName || 'Hardware'}</td>
                    <td className="fw-medium text-dark">{line.description}</td>
                    <td className="text-end font-monospace">{line.quantity}</td>
                    <td className="text-muted">{line.uomCode || 'Each'}</td>
                    <td className="text-end font-monospace">
                      ${Number(line.estimatedUnitPrice).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                    </td>
                    <td className="text-end pe-4 fw-bold font-monospace text-dark">
                      ${Number(line.lineTotal).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        {/* Document Attachments Section (FR-DOC-001..006) */}
        <div className="card border-0 shadow-sm mb-4">
          <div className="card-header bg-white py-3 d-flex align-items-center justify-content-between">
            <div className="d-flex align-items-center gap-2">
              <FileText size={18} className="text-primary" />
              <h2 className="h6 mb-0 fw-bold">Supporting Documents & Attachments</h2>
            </div>
            <label className="btn btn-sm btn-outline-primary d-flex align-items-center gap-1 mb-0 cursor-pointer">
              <Upload size={14} />
              <span>{uploadingFile ? 'Uploading...' : 'Upload Attachment'}</span>
              <input
                type="file"
                className="d-none"
                onChange={handleFileUpload}
                disabled={uploadingFile}
                accept=".pdf,.png,.jpg,.jpeg,.xlsx,.docx,.csv"
              />
            </label>
          </div>
          <div className="card-body p-3">
            {uploadError && (
              <div className="alert alert-danger py-2 small mb-3">{uploadError}</div>
            )}
            {documents.length === 0 ? (
              <div className="text-center py-4 text-muted small">
                No attachments uploaded. Supported formats: PDF, PNG, JPEG, Excel, Word (Max 10MB).
              </div>
            ) : (
              <div className="list-group list-group-flush">
                {documents.map((doc) => (
                  <div
                    key={doc.id}
                    className="list-group-item d-flex align-items-center justify-content-between px-2 py-2"
                  >
                    <div className="d-flex align-items-center gap-3">
                      <FileCheck size={20} className="text-success" />
                      <div>
                        <div className="fw-semibold text-dark small">{doc.originalFileName}</div>
                        <div className="text-muted" style={{ fontSize: '0.75rem' }}>
                          {(doc.fileSizeBytes / 1024).toFixed(1)} KB • v{doc.currentVersion} • SHA256:{' '}
                          <span className="font-monospace">{doc.checksumSha256.substring(0, 12)}...</span>
                        </div>
                      </div>
                    </div>
                    <div className="d-flex align-items-center gap-2">
                      <button
                        className="btn btn-sm btn-outline-secondary d-flex align-items-center gap-1"
                        onClick={() => handleDownload(doc.id)}
                        title="Download Protected File"
                      >
                        <Download size={14} /> Download
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        {/* Approval Timeline Section (FR-APR-010) */}
        <ApprovalTimeline timeline={timeline} loading={timelineLoading} />
      </div>

      {/* Cancel Requisition Modal */}
      {cancelModalOpen && (
        <div className="modal show d-block" tabIndex={-1} style={{ backgroundColor: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog modal-dialog-centered">
            <div className="modal-content">
              <div className="modal-header">
                <h5 className="modal-title fw-bold">Cancel Requisition</h5>
                <button type="button" className="btn-close" onClick={() => setCancelModalOpen(false)} />
              </div>
              <div className="modal-body">
                <p className="text-muted small">
                  Cancellation is an irreversible terminal state. Please provide an explicit reason.
                </p>
                <label className="form-label small fw-semibold" htmlFor="cancelReason">
                  Cancellation Reason *
                </label>
                <textarea
                  id="cancelReason"
                  className="form-control"
                  rows={3}
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                  placeholder="e.g. Project scope deprioritized"
                  required
                />
              </div>
              <div className="modal-footer">
                <button type="button" className="btn btn-secondary" onClick={() => setCancelModalOpen(false)}>
                  Close
                </button>
                <button
                  type="button"
                  className="btn btn-danger"
                  disabled={!cancelReason.trim()}
                  onClick={handleCancelRequisition}
                >
                  Confirm Cancellation
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Decision Modal (FR-APR-003, FR-APR-005) */}
      {decisionModalOpen && (
        <div className="modal show d-block" tabIndex={-1} style={{ backgroundColor: 'rgba(0,0,0,0.5)' }}>
          <div className="modal-dialog modal-dialog-centered">
            <div className="modal-content">
              <div className="modal-header">
                <h5 className="modal-title fw-bold">
                  {decisionType === 'APPROVE' && 'Approve Requisition'}
                  {decisionType === 'REJECT' && 'Reject Requisition'}
                  {decisionType === 'RETURN' && 'Return for Correction'}
                </h5>
                <button type="button" className="btn-close" onClick={() => setDecisionModalOpen(false)} />
              </div>
              <div className="modal-body">
                <div className="mb-3">
                  <label className="form-label small fw-semibold">Decision Type</label>
                  <select
                    className="form-select"
                    value={decisionType}
                    onChange={(e: any) => setDecisionType(e.target.value)}
                  >
                    <option value="APPROVE">Approve</option>
                    <option value="RETURN">Return for Correction (Mandatory Comment)</option>
                    <option value="REJECT">Reject (Terminal State, Mandatory Comment)</option>
                  </select>
                </div>

                <div className="mb-3">
                  <label className="form-label small fw-semibold" htmlFor="decisionComment">
                    Decision Remarks {decisionType !== 'APPROVE' && '* (Mandatory)'}
                  </label>
                  <textarea
                    id="decisionComment"
                    className="form-control"
                    rows={3}
                    placeholder={
                      decisionType === 'APPROVE'
                        ? 'Optional approval comments...'
                        : 'Explain required changes or reasons for rejection...'
                    }
                    value={decisionComment}
                    onChange={(e) => setDecisionComment(e.target.value)}
                    required={decisionType !== 'APPROVE'}
                  />
                </div>
              </div>
              <div className="modal-footer">
                <button type="button" className="btn btn-secondary" onClick={() => setDecisionModalOpen(false)}>
                  Cancel
                </button>
                <button
                  type="button"
                  className={`btn ${
                    decisionType === 'APPROVE'
                      ? 'btn-success'
                      : decisionType === 'RETURN'
                      ? 'btn-warning text-dark'
                      : 'btn-danger'
                  }`}
                  disabled={decisionType !== 'APPROVE' && !decisionComment.trim()}
                  onClick={handleRecordDecision}
                >
                  Record {decisionType}
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
