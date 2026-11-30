import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Building2,
  CreditCard,
  FileCheck,
  Mail,
  MapPin,
  Phone,
  Save,
  ShieldCheck,
  TrendingUp,
  User as UserIcon,
  AlertCircle,
  CheckCircle2,
} from 'lucide-react';
import {
  vendorApi,
  VendorSelfProfile,
  UpdateMyVendorProfilePayload,
} from '../../api/vendorApi';
import { StatusBadge } from '../../components/common/StatusBadge';

export const VendorSelfServiceView: React.FC = () => {
  const [profile, setProfile] = useState<VendorSelfProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [editing, setEditing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const [form, setForm] = useState<UpdateMyVendorProfilePayload>({
    primaryContactName: '',
    primaryContactEmail: '',
    primaryContactPhone: '',
    addressLine1: '',
    addressLine2: '',
    city: '',
    state: '',
    postalCode: '',
    country: '',
  });

  const syncForm = (data: VendorSelfProfile) => {
    setForm({
      primaryContactName: data.primaryContactName || '',
      primaryContactEmail: data.primaryContactEmail || '',
      primaryContactPhone: data.primaryContactPhone || '',
      addressLine1: data.addressLine1 || '',
      addressLine2: data.addressLine2 || '',
      city: data.city || '',
      state: data.state || '',
      postalCode: data.postalCode || '',
      country: data.country || '',
    });
  };

  const loadProfile = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const data = await vendorApi.getMyProfile();
      setProfile(data);
      syncForm(data);
    } catch (err: any) {
      setError(err?.message || 'Failed to load vendor profile.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadProfile();
  }, [loadProfile]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!form.primaryContactName.trim() || !form.primaryContactEmail.trim()) {
      setError('Primary contact name and email are required.');
      return;
    }

    try {
      setSaving(true);
      setError(null);
      setSuccess(null);
      const updated = await vendorApi.updateMyProfile({
        primaryContactName: form.primaryContactName.trim(),
        primaryContactEmail: form.primaryContactEmail.trim(),
        primaryContactPhone: form.primaryContactPhone?.trim() || undefined,
        addressLine1: form.addressLine1?.trim() || undefined,
        addressLine2: form.addressLine2?.trim() || undefined,
        city: form.city?.trim() || undefined,
        state: form.state?.trim() || undefined,
        postalCode: form.postalCode?.trim() || undefined,
        country: form.country?.trim() || undefined,
      });
      setProfile(updated);
      syncForm(updated);
      setEditing(false);
      setSuccess('Contact and address details updated successfully.');
    } catch (err: any) {
      setError(err?.message || 'Failed to update vendor profile.');
    } finally {
      setSaving(false);
    }
  };

  const handleCancelEdit = () => {
    if (profile) {
      syncForm(profile);
    }
    setEditing(false);
    setError(null);
  };

  if (loading) {
    return (
      <div className="container-fluid py-5 text-center">
        <div className="spinner-border text-primary" role="status" />
        <p className="mt-2 text-muted">Loading vendor profile...</p>
      </div>
    );
  }

  if (!profile) {
    return (
      <div className="container-fluid py-4">
        <div className="alert alert-danger d-flex align-items-center justify-content-between" role="alert">
          <div className="d-flex align-items-center gap-2">
            <AlertCircle size={18} />
            <span>{error || 'Vendor profile is not available for your account.'}</span>
          </div>
          <button type="button" className="btn btn-sm btn-outline-danger" onClick={loadProfile}>
            Retry
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="container-fluid py-4">
      {/* Header */}
      <div className="d-flex flex-wrap align-items-start align-items-md-center justify-content-between gap-3 mb-4">
        <div>
          <div className="d-flex flex-wrap align-items-center gap-2">
            <h2 className="mb-0 fw-bold d-flex align-items-center gap-2">
              <Building2 size={24} className="text-primary" />
              {profile.legalName || profile.name}
            </h2>
            <StatusBadge status={profile.status} />
          </div>
          <p className="text-muted small mb-0 mt-1">
            Vendor Code: <span className="fw-semibold text-dark">{profile.vendorCode}</span>
            {profile.businessType ? ` · ${profile.businessType}` : ''}
            {` · Payment Terms: Net ${profile.paymentTermsDays} Days`}
          </p>
        </div>

        <div className="d-flex flex-wrap gap-2">
          <Link
            to="/vendors/my-scorecard"
            className="btn btn-outline-primary d-inline-flex align-items-center gap-2"
          >
            <TrendingUp size={16} /> Performance Scorecard
          </Link>
          {!editing && (
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => {
                setSuccess(null);
                setError(null);
                setEditing(true);
              }}
            >
              Edit Contact Profile
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="alert alert-danger alert-dismissible fade show d-flex align-items-center gap-2" role="alert">
          <AlertCircle size={18} />
          <span>{error}</span>
          <button type="button" className="btn-close" onClick={() => setError(null)} aria-label="Close" />
        </div>
      )}

      {success && (
        <div className="alert alert-success alert-dismissible fade show d-flex align-items-center gap-2" role="alert">
          <CheckCircle2 size={18} />
          <span>{success}</span>
          <button type="button" className="btn-close" onClick={() => setSuccess(null)} aria-label="Close" />
        </div>
      )}

      <div className="row g-4">
        {/* Company & Contact Details */}
        <div className="col-lg-7">
          <div className="card shadow-sm border-0 h-100">
            <div className="card-header bg-white py-3 border-bottom d-flex justify-content-between align-items-center">
              <h5 className="card-title mb-0 fw-semibold d-flex align-items-center gap-2">
                <UserIcon size={18} className="text-primary" />
                Company & Primary Contact
              </h5>
              <span className="badge bg-light text-dark border">Self-Service Portal</span>
            </div>

            <div className="card-body">
              {/* Read-only commercial identifiers */}
              <div className="row g-3 mb-4 pb-3 border-bottom">
                <div className="col-sm-6">
                  <div className="small text-muted">Display Name</div>
                  <div className="fw-semibold">{profile.name}</div>
                </div>
                <div className="col-sm-6">
                  <div className="small text-muted">Legal Entity Name</div>
                  <div className="fw-semibold">{profile.legalName}</div>
                </div>
                <div className="col-sm-6">
                  <div className="small text-muted">Tax ID / EIN</div>
                  <div className="fw-semibold">{profile.taxId}</div>
                </div>
                <div className="col-sm-6">
                  <div className="small text-muted">Approval Status</div>
                  <div className="d-flex align-items-center gap-2 mt-1">
                    <StatusBadge status={profile.status} />
                  </div>
                </div>
              </div>

              {editing ? (
                <form onSubmit={handleSave} className="row g-3">
                  <div className="col-md-6">
                    <label className="form-label small fw-semibold" htmlFor="vendor-contact-name">
                      Primary Contact Name *
                    </label>
                    <input
                      id="vendor-contact-name"
                      type="text"
                      className="form-control"
                      value={form.primaryContactName}
                      onChange={(e) => setForm((f) => ({ ...f, primaryContactName: e.target.value }))}
                      required
                      disabled={saving}
                    />
                  </div>

                  <div className="col-md-6">
                    <label className="form-label small fw-semibold" htmlFor="vendor-contact-email">
                      Primary Contact Email *
                    </label>
                    <input
                      id="vendor-contact-email"
                      type="email"
                      className="form-control"
                      value={form.primaryContactEmail}
                      onChange={(e) => setForm((f) => ({ ...f, primaryContactEmail: e.target.value }))}
                      required
                      disabled={saving}
                    />
                  </div>

                  <div className="col-md-6">
                    <label className="form-label small fw-semibold" htmlFor="vendor-contact-phone">
                      Phone Number
                    </label>
                    <input
                      id="vendor-contact-phone"
                      type="text"
                      className="form-control"
                      value={form.primaryContactPhone || ''}
                      onChange={(e) => setForm((f) => ({ ...f, primaryContactPhone: e.target.value }))}
                      disabled={saving}
                    />
                  </div>

                  <div className="col-md-6">
                    <label className="form-label small fw-semibold" htmlFor="vendor-country">
                      Country
                    </label>
                    <input
                      id="vendor-country"
                      type="text"
                      className="form-control"
                      value={form.country || ''}
                      onChange={(e) => setForm((f) => ({ ...f, country: e.target.value }))}
                      disabled={saving}
                    />
                  </div>

                  <div className="col-12">
                    <label className="form-label small fw-semibold" htmlFor="vendor-address1">
                      Address Line 1
                    </label>
                    <input
                      id="vendor-address1"
                      type="text"
                      className="form-control"
                      value={form.addressLine1 || ''}
                      onChange={(e) => setForm((f) => ({ ...f, addressLine1: e.target.value }))}
                      disabled={saving}
                    />
                  </div>

                  <div className="col-md-4">
                    <label className="form-label small fw-semibold" htmlFor="vendor-city">
                      City
                    </label>
                    <input
                      id="vendor-city"
                      type="text"
                      className="form-control"
                      value={form.city || ''}
                      onChange={(e) => setForm((f) => ({ ...f, city: e.target.value }))}
                      disabled={saving}
                    />
                  </div>

                  <div className="col-md-4">
                    <label className="form-label small fw-semibold" htmlFor="vendor-state">
                      State / Region
                    </label>
                    <input
                      id="vendor-state"
                      type="text"
                      className="form-control"
                      value={form.state || ''}
                      onChange={(e) => setForm((f) => ({ ...f, state: e.target.value }))}
                      disabled={saving}
                    />
                  </div>

                  <div className="col-md-4">
                    <label className="form-label small fw-semibold" htmlFor="vendor-postal">
                      Postal Code
                    </label>
                    <input
                      id="vendor-postal"
                      type="text"
                      className="form-control"
                      value={form.postalCode || ''}
                      onChange={(e) => setForm((f) => ({ ...f, postalCode: e.target.value }))}
                      disabled={saving}
                    />
                  </div>

                  <div className="col-12 d-flex justify-content-end gap-2 mt-3">
                    <button
                      type="button"
                      className="btn btn-outline-secondary"
                      onClick={handleCancelEdit}
                      disabled={saving}
                    >
                      Cancel
                    </button>
                    <button
                      type="submit"
                      className="btn btn-primary d-inline-flex align-items-center gap-2"
                      disabled={saving}
                    >
                      <Save size={16} />
                      {saving ? 'Saving Changes...' : 'Save Contact Details'}
                    </button>
                  </div>
                </form>
              ) : (
                <div className="row g-3">
                  <div className="col-sm-6">
                    <div className="small text-muted">Primary Contact</div>
                    <div className="fw-semibold">{profile.primaryContactName || '—'}</div>
                  </div>
                  <div className="col-sm-6">
                    <div className="small text-muted d-flex align-items-center gap-1">
                      <Mail size={13} /> Contact Email
                    </div>
                    <div className="fw-semibold">{profile.primaryContactEmail || '—'}</div>
                  </div>
                  <div className="col-sm-6">
                    <div className="small text-muted d-flex align-items-center gap-1">
                      <Phone size={13} /> Phone
                    </div>
                    <div className="fw-semibold">{profile.primaryContactPhone || 'Not provided'}</div>
                  </div>
                  <div className="col-sm-6">
                    <div className="small text-muted d-flex align-items-center gap-1">
                      <MapPin size={13} /> Location
                    </div>
                    <div className="fw-semibold">
                      {[profile.addressLine1, profile.city, profile.state, profile.postalCode, profile.country]
                        .filter(Boolean)
                        .join(', ') || 'Not provided'}
                    </div>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Masked Banking & Security Summary */}
        <div className="col-lg-5">
          <div className="card shadow-sm border-0 h-100">
            <div className="card-header bg-white py-3 border-bottom d-flex justify-content-between align-items-center">
              <h5 className="card-title mb-0 fw-semibold d-flex align-items-center gap-2">
                <CreditCard size={18} className="text-primary" />
                Settlement Banking (Masked)
              </h5>
              <ShieldCheck size={18} className="text-success" />
            </div>

            <div className="card-body">
              {profile.bankDetails ? (
                <div className="d-flex flex-column gap-3">
                  <div>
                    <div className="small text-muted">Bank Institution</div>
                    <div className="fw-semibold">{profile.bankDetails.bankName}</div>
                  </div>
                  <div className="row g-3">
                    <div className="col-6">
                      <div className="small text-muted">Account Number</div>
                      <div className="fw-semibold font-monospace">{profile.bankDetails.accountNumberMask}</div>
                    </div>
                    <div className="col-6">
                      <div className="small text-muted">Routing Code</div>
                      <div className="fw-semibold font-monospace">{profile.bankDetails.routingCode}</div>
                    </div>
                    <div className="col-6">
                      <div className="small text-muted">Branch</div>
                      <div className="fw-semibold">{profile.bankDetails.branchName || '—'}</div>
                    </div>
                    <div className="col-6">
                      <div className="small text-muted">Account Type</div>
                      <div className="fw-semibold">{profile.bankDetails.accountType || 'CURRENT'}</div>
                    </div>
                  </div>
                  <div className="alert alert-light border small text-muted mb-0">
                    Bank account numbers are encrypted at rest and masked in the vendor portal. Contact Procurement Administration to initiate banking master changes.
                  </div>
                </div>
              ) : (
                <div className="text-muted py-4 text-center">
                  No settlement bank details configured yet.
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Compliance Documents */}
        <div className="col-12">
          <div className="card shadow-sm border-0">
            <div className="card-header bg-white py-3 border-bottom d-flex justify-content-between align-items-center">
              <h5 className="card-title mb-0 fw-semibold d-flex align-items-center gap-2">
                <FileCheck size={18} className="text-primary" />
                Compliance & Verification Documents
              </h5>
              <span className="small text-muted">{profile.documents.length} document(s) on file</span>
            </div>
            <div className="table-responsive">
              <table className="table table-hover align-middle mb-0">
                <thead className="table-light small text-uppercase">
                  <tr>
                    <th>Document Type</th>
                    <th>File Name</th>
                    <th>Issued</th>
                    <th>Expires</th>
                    <th>Verification Status</th>
                  </tr>
                </thead>
                <tbody>
                  {profile.documents.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="text-center py-4 text-muted">
                        No compliance documents uploaded yet.
                      </td>
                    </tr>
                  ) : (
                    profile.documents.map((doc) => (
                      <tr key={doc.id}>
                        <td className="fw-semibold">{doc.documentType}</td>
                        <td>{doc.documentName}</td>
                        <td className="small text-muted">
                          {doc.issuedDate ? new Date(doc.issuedDate).toLocaleDateString() : '—'}
                        </td>
                        <td className="small text-muted">
                          {doc.expiryDate ? new Date(doc.expiryDate).toLocaleDateString() : '—'}
                          {doc.isExpired && <span className="badge bg-danger ms-2">Expired</span>}
                        </td>
                        <td>
                          <StatusBadge status={doc.verificationStatus} />
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
