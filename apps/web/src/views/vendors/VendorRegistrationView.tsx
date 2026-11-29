import React, { useEffect, useState } from 'react';
import { useSearchParams, useNavigate } from 'react-router-dom';
import { vendorApi } from '../../api/vendorApi';

export const VendorRegistrationView: React.FC = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const token = searchParams.get('token');

  const [verifyingToken, setVerifyingToken] = useState(true);
  const [tokenError, setTokenError] = useState<string | null>(null);

  const [formData, setFormData] = useState({
    legalName: '',
    tradeName: '',
    taxId: '',
    businessStructure: 'CORPORATION',
    contactPhone: '',
    currency: 'USD',
    paymentTerms: 'NET_30',
    bankName: '',
    routingNumber: '',
    accountNumber: '',
    accountHolderName: '',
  });

  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [registeredVendor, setRegisteredVendor] = useState<{ id: string; vendorCode: string; legalName: string } | null>(null);

  useEffect(() => {
    if (!token) {
      setVerifyingToken(false);
      setTokenError('Missing invitation token. Please check the onboarding link received in your invitation email.');
      return;
    }

    const checkToken = async () => {
      try {
        const res = await vendorApi.verifyInvitationToken(token);
        if (res.valid) {
          setFormData((prev) => ({
            ...prev,
            legalName: res.legalName || '',
          }));
        } else {
          setTokenError('The onboarding invitation token is invalid or has expired.');
        }
      } catch (err: any) {
        setTokenError(err.message || 'Unable to verify invitation token.');
      } finally {
        setVerifyingToken(false);
      }
    };

    checkToken();
  }, [token]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token) return;
    setSubmitting(true);
    setSubmitError(null);

    try {
      const v = await vendorApi.registerVendor({
        token,
        legalName: formData.legalName,
        tradeName: formData.tradeName || undefined,
        taxId: formData.taxId,
        businessStructure: formData.businessStructure,
        contactPhone: formData.contactPhone || undefined,
        currency: formData.currency,
        paymentTerms: formData.paymentTerms,
        bankName: formData.bankName,
        routingNumber: formData.routingNumber,
        accountNumber: formData.accountNumber,
        accountHolderName: formData.accountHolderName,
      });

      setRegisteredVendor({
        id: v.id,
        vendorCode: v.vendorCode,
        legalName: v.legalName,
      });
    } catch (err: any) {
      setSubmitError(err.message || 'Vendor onboarding failed. Please ensure the Tax ID is unique.');
    } finally {
      setSubmitting(false);
    }
  };

  if (verifyingToken) {
    return (
      <div style={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', background: 'var(--color-bg)' }}>
        <div style={{ textAlign: 'center', color: 'var(--color-text-secondary)' }}>
          Verifying onboarding invitation token...
        </div>
      </div>
    );
  }

  if (tokenError) {
    return (
      <div style={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', background: 'var(--color-bg)', padding: '1rem' }}>
        <div className="card" style={{ maxWidth: '480px', width: '100%', padding: '2rem', textAlign: 'center', background: 'var(--color-surface)', borderRadius: '8px', border: '1px solid var(--color-border)' }}>
          <div style={{ fontSize: '2.5rem', marginBottom: '1rem' }}>⚠️</div>
          <h2 style={{ margin: '0 0 0.5rem', fontSize: '1.25rem' }}>Invalid or Expired Invitation</h2>
          <p style={{ color: 'var(--color-text-secondary)', fontSize: '0.9rem', marginBottom: '1.5rem' }}>
            {tokenError}
          </p>
          <button className="btn btn-primary" onClick={() => navigate('/login')}>
            Return to Login
          </button>
        </div>
      </div>
    );
  }

  if (registeredVendor) {
    return (
      <div style={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', background: 'var(--color-bg)', padding: '1rem' }}>
        <div className="card" style={{ maxWidth: '520px', width: '100%', padding: '2.5rem', textAlign: 'center', background: 'var(--color-surface)', borderRadius: '8px', border: '1px solid var(--color-border)', boxShadow: '0 10px 15px -3px rgba(0,0,0,0.1)' }}>
          <div style={{ fontSize: '3rem', marginBottom: '1rem', color: '#16a34a' }}>✓</div>
          <h2 style={{ margin: '0 0 0.5rem', fontSize: '1.5rem' }}>Onboarding Submitted!</h2>
          <p style={{ color: 'var(--color-text-secondary)', fontSize: '0.9rem', marginBottom: '1.5rem' }}>
            Thank you, <strong>{registeredVendor.legalName}</strong>. Your onboarding registration has been recorded under vendor reference code:
          </p>
          <div style={{ fontFamily: 'monospace', fontSize: '1.25rem', fontWeight: 600, background: 'var(--color-bg-secondary)', padding: '0.75rem', borderRadius: '4px', marginBottom: '1.5rem', letterSpacing: '1px' }}>
            {registeredVendor.vendorCode}
          </div>
          <p style={{ fontSize: '0.85rem', color: 'var(--color-text-secondary)', marginBottom: '1.5rem' }}>
            Our procurement team has received your commercial and encrypted banking credentials and will review your compliance documentation shortly.
          </p>
          <button className="btn btn-primary" onClick={() => navigate('/login')}>
            Finish & Return
          </button>
        </div>
      </div>
    );
  }

  return (
    <div style={{ minHeight: '100vh', background: 'var(--color-bg)', padding: '2rem 1rem' }}>
      <div style={{ maxWidth: '720px', margin: '0 auto' }}>
        <div style={{ textAlign: 'center', marginBottom: '2rem' }}>
          <h1 style={{ margin: 0, fontSize: '1.75rem', fontWeight: 700 }}>ProcureX Supplier Onboarding</h1>
          <p style={{ margin: '0.5rem 0 0', color: 'var(--color-text-secondary)', fontSize: '0.9rem' }}>
            Complete your commercial vendor profile and encrypted banking settlement details (FR-VEN-002..007).
          </p>
        </div>

        {submitError && (
          <div className="alert alert-danger mb-4" role="alert" aria-live="assertive">
            <strong>Registration Error:</strong> {submitError}
          </div>
        )}

        <form onSubmit={handleSubmit} className="card border-0 p-3 p-sm-4">
          <h2 className="h5 pb-2 mb-3 border-bottom">
            1. Commercial Entity Information
          </h2>

          <div className="row g-3 mb-3">
            <div className="col-12 col-md-6">
              <label className="form-label-px" htmlFor="vreg-legal-name">
                Legal Registered Name *
              </label>
              <input
                id="vreg-legal-name"
                type="text"
                required
                value={formData.legalName}
                onChange={(e) => setFormData({ ...formData, legalName: e.target.value })}
                className="form-control-px"
              />
            </div>
            <div className="col-12 col-md-6">
              <label className="form-label-px" htmlFor="vreg-trade-name">
                Trade Name (DBA)
              </label>
              <input
                id="vreg-trade-name"
                type="text"
                value={formData.tradeName}
                onChange={(e) => setFormData({ ...formData, tradeName: e.target.value })}
                className="form-control-px"
              />
            </div>
          </div>

          <div className="row g-3 mb-3">
            <div className="col-12 col-md-6">
              <label className="form-label-px" htmlFor="vreg-tax-id">
                Tax Identifier (EIN / VAT / TIN) *
              </label>
              <input
                id="vreg-tax-id"
                type="text"
                required
                placeholder="XX-XXXXXXX"
                value={formData.taxId}
                onChange={(e) => setFormData({ ...formData, taxId: e.target.value })}
                className="form-control-px font-monospace"
              />
              <span className="small text-secondary">
                Duplicate tax IDs are strictly checked (FR-VEN-006).
              </span>
            </div>
            <div className="col-12 col-md-6">
              <label className="form-label-px" htmlFor="vreg-structure">
                Business Structure *
              </label>
              <select
                id="vreg-structure"
                value={formData.businessStructure}
                onChange={(e) => setFormData({ ...formData, businessStructure: e.target.value })}
                className="form-control-px"
              >
                <option value="CORPORATION">Corporation (C-Corp / S-Corp)</option>
                <option value="LLC">Limited Liability Company (LLC)</option>
                <option value="PARTNERSHIP">Partnership</option>
                <option value="SOLE_PROPRIETORSHIP">Sole Proprietorship</option>
                <option value="NON_PROFIT">Non-Profit Organization</option>
              </select>
            </div>
          </div>

          <div className="row g-3 mb-4">
            <div className="col-12 col-md-4">
              <label className="form-label-px" htmlFor="vreg-phone">
                Contact Phone
              </label>
              <input
                id="vreg-phone"
                type="tel"
                placeholder="+1 555-0199"
                value={formData.contactPhone}
                onChange={(e) => setFormData({ ...formData, contactPhone: e.target.value })}
                className="form-control-px"
              />
            </div>
            <div className="col-12 col-md-4">
              <label className="form-label-px" htmlFor="vreg-currency">
                Operating Currency *
              </label>
              <select
                id="vreg-currency"
                value={formData.currency}
                onChange={(e) => setFormData({ ...formData, currency: e.target.value })}
                className="form-control-px"
              >
                <option value="USD">USD ($)</option>
                <option value="EUR">EUR (€)</option>
                <option value="GBP">GBP (£)</option>
                <option value="CAD">CAD ($)</option>
              </select>
            </div>
            <div className="col-12 col-md-4">
              <label className="form-label-px" htmlFor="vreg-payment-terms">
                Payment Terms *
              </label>
              <select
                id="vreg-payment-terms"
                value={formData.paymentTerms}
                onChange={(e) => setFormData({ ...formData, paymentTerms: e.target.value })}
                className="form-control-px"
              >
                <option value="NET_30">Net 30 Days</option>
                <option value="NET_60">Net 60 Days</option>
                <option value="NET_15">Net 15 Days</option>
                <option value="DUE_ON_RECEIPT">Due on Receipt</option>
              </select>
            </div>
          </div>

          <h2 className="h5 pb-2 mb-2 border-bottom d-flex flex-wrap align-items-center justify-content-between gap-2">
            <span>2. Banking & Disbursement Details</span>
            <span className="badge bg-secondary-subtle text-secondary fw-normal">
              AES-256-GCM Encrypted (FR-VEN-007)
            </span>
          </h2>
          <p className="small text-secondary mb-3">
            Your account numbers are encrypted at rest using envelope encryption and are accessible only to authorized procurement auditors.
          </p>

          <div className="row g-3 mb-3">
            <div className="col-12 col-md-6">
              <label className="form-label-px" htmlFor="vreg-bank-name">
                Financial Institution / Bank Name *
              </label>
              <input
                id="vreg-bank-name"
                type="text"
                required
                placeholder="e.g., JPMorgan Chase Bank, N.A."
                value={formData.bankName}
                onChange={(e) => setFormData({ ...formData, bankName: e.target.value })}
                className="form-control-px"
              />
            </div>
            <div className="col-12 col-md-6">
              <label className="form-label-px" htmlFor="vreg-account-holder">
                Account Holder Registered Name *
              </label>
              <input
                id="vreg-account-holder"
                type="text"
                required
                placeholder="Matches bank record legal entity"
                value={formData.accountHolderName}
                onChange={(e) => setFormData({ ...formData, accountHolderName: e.target.value })}
                className="form-control-px"
              />
            </div>
          </div>

          <div className="row g-3 mb-4">
            <div className="col-12 col-md-6">
              <label className="form-label-px" htmlFor="vreg-routing-number">
                Routing Transit Number (ABA / Sort) *
              </label>
              <input
                id="vreg-routing-number"
                type="text"
                required
                maxLength={9}
                placeholder="9-digit Routing Number"
                value={formData.routingNumber}
                onChange={(e) => setFormData({ ...formData, routingNumber: e.target.value })}
                className="form-control-px font-monospace"
              />
            </div>
            <div className="col-12 col-md-6">
              <label className="form-label-px" htmlFor="vreg-account-number">
                Account Number *
              </label>
              <input
                id="vreg-account-number"
                type="text"
                required
                placeholder="Full Disbursement Account Number"
                value={formData.accountNumber}
                onChange={(e) => setFormData({ ...formData, accountNumber: e.target.value })}
                className="form-control-px font-monospace"
              />
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '1rem' }}>
            <button
              type="submit"
              className="btn btn-primary"
              disabled={submitting}
              style={{ minWidth: '180px', padding: '0.75rem 1.5rem', fontSize: '1rem' }}
              id="btn-submit-registration"
            >
              {submitting ? 'Submitting Details...' : 'Complete Onboarding'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
