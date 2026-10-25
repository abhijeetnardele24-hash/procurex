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
          <div className="alert alert-danger" style={{ marginBottom: '1.5rem', padding: '1rem', background: '#fee2e2', color: '#991b1b', borderRadius: '6px', border: '1px solid #fecaca' }}>
            <strong>Registration Error:</strong> {submitError}
          </div>
        )}

        <form onSubmit={handleSubmit} className="card" style={{ background: 'var(--color-surface)', padding: '2rem', borderRadius: '8px', border: '1px solid var(--color-border)', boxShadow: '0 4px 6px -1px rgba(0,0,0,0.05)' }}>
          <h2 style={{ fontSize: '1.15rem', margin: '0 0 1rem', paddingBottom: '0.5rem', borderBottom: '1px solid var(--color-border)' }}>
            1. Commercial Entity Information
          </h2>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', marginBottom: '1rem' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Legal Registered Name *
              </label>
              <input
                type="text"
                required
                value={formData.legalName}
                onChange={(e) => setFormData({ ...formData, legalName: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Trade Name (DBA)
              </label>
              <input
                type="text"
                value={formData.tradeName}
                onChange={(e) => setFormData({ ...formData, tradeName: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
              />
            </div>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', marginBottom: '1rem' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Tax Identifier (EIN / VAT / TIN) *
              </label>
              <input
                type="text"
                required
                placeholder="XX-XXXXXXX"
                value={formData.taxId}
                onChange={(e) => setFormData({ ...formData, taxId: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'monospace' }}
              />
              <span style={{ fontSize: '0.75rem', color: 'var(--color-text-secondary)' }}>
                Duplicate tax IDs are strictly checked (FR-VEN-006).
              </span>
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Business Structure *
              </label>
              <select
                value={formData.businessStructure}
                onChange={(e) => setFormData({ ...formData, businessStructure: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
              >
                <option value="CORPORATION">Corporation (C-Corp / S-Corp)</option>
                <option value="LLC">Limited Liability Company (LLC)</option>
                <option value="PARTNERSHIP">Partnership</option>
                <option value="SOLE_PROPRIETORSHIP">Sole Proprietorship</option>
                <option value="NON_PROFIT">Non-Profit Organization</option>
              </select>
            </div>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: '1rem', marginBottom: '1.5rem' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Contact Phone
              </label>
              <input
                type="tel"
                placeholder="+1 555-0199"
                value={formData.contactPhone}
                onChange={(e) => setFormData({ ...formData, contactPhone: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Operating Currency *
              </label>
              <select
                value={formData.currency}
                onChange={(e) => setFormData({ ...formData, currency: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
              >
                <option value="USD">USD ($)</option>
                <option value="EUR">EUR (€)</option>
                <option value="GBP">GBP (£)</option>
                <option value="CAD">CAD ($)</option>
              </select>
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Payment Terms *
              </label>
              <select
                value={formData.paymentTerms}
                onChange={(e) => setFormData({ ...formData, paymentTerms: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
              >
                <option value="NET_30">Net 30 Days</option>
                <option value="NET_60">Net 60 Days</option>
                <option value="NET_15">Net 15 Days</option>
                <option value="DUE_ON_RECEIPT">Due on Receipt</option>
              </select>
            </div>
          </div>

          <h2 style={{ fontSize: '1.15rem', margin: '1.5rem 0 0.5rem', paddingBottom: '0.5rem', borderBottom: '1px solid var(--color-border)', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
            <span>2. Banking & Disbursement Details</span>
            <span style={{ fontSize: '0.75rem', fontWeight: 400, color: 'var(--color-text-secondary)', background: 'var(--color-bg-secondary)', padding: '0.2rem 0.5rem', borderRadius: '4px' }}>
              🔒 AES-256-GCM Encrypted (FR-VEN-007)
            </span>
          </h2>
          <p style={{ margin: '0 0 1rem', fontSize: '0.8rem', color: 'var(--color-text-secondary)' }}>
            Your account numbers are encrypted at rest using envelope encryption and are accessible only to authorized procurement auditors.
          </p>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', marginBottom: '1rem' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Financial Institution / Bank Name *
              </label>
              <input
                type="text"
                required
                placeholder="e.g., JPMorgan Chase Bank, N.A."
                value={formData.bankName}
                onChange={(e) => setFormData({ ...formData, bankName: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Account Holder Registered Name *
              </label>
              <input
                type="text"
                required
                placeholder="Matches bank record legal entity"
                value={formData.accountHolderName}
                onChange={(e) => setFormData({ ...formData, accountHolderName: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)' }}
              />
            </div>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', marginBottom: '2rem' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Routing Transit Number (ABA / Sort) *
              </label>
              <input
                type="text"
                required
                maxLength={9}
                placeholder="9-digit Routing Number"
                value={formData.routingNumber}
                onChange={(e) => setFormData({ ...formData, routingNumber: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'monospace' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 500, marginBottom: '0.25rem' }}>
                Account Number *
              </label>
              <input
                type="text"
                required
                placeholder="Full Disbursement Account Number"
                value={formData.accountNumber}
                onChange={(e) => setFormData({ ...formData, accountNumber: e.target.value })}
                style={{ width: '100%', padding: '0.5rem', borderRadius: '4px', border: '1px solid var(--color-border)', fontFamily: 'monospace' }}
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
