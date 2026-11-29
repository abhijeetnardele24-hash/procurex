import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as AuthContextModule from '../../context/AuthContext';
import { quotationApi, QuotationDetail } from '../../api/quotationApi';
import { rfqApi, RfqDetail } from '../../api/rfqApi';
import { QuotationEditorView } from './QuotationEditorView';

vi.mock('../../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

vi.mock('../../api/quotationApi', () => ({
  quotationApi: {
    getById: vi.fn(),
    submit: vi.fn(),
    create: vi.fn(),
    update: vi.fn(),
    withdraw: vi.fn(),
  },
}));

vi.mock('../../api/rfqApi', () => ({
  rfqApi: {
    getById: vi.fn(),
  },
}));

const rfqStub: RfqDetail = {
  id: 'rfq-1',
  orgId: 'org-1',
  rfqNumber: 'RFQ-2026-0001',
  title: 'Networking Gear',
  currency: 'USD',
  status: 'OPEN',
  responseDeadline: '2026-12-31T17:00:00Z',
  version: 1,
  createdBy: 'usr-admin',
  createdAt: '2026-11-01T10:00:00Z',
  updatedAt: '2026-11-01T10:00:00Z',
  lines: [{ id: 'line-1', lineNumber: 1, description: 'Switch 48p', quantity: 2, unitOfMeasure: 'UNIT' }],
  invitations: [],
};

const draftQuote: QuotationDetail = {
  id: 'qt-1',
  rfqId: 'rfq-1',
  rfqNumber: 'RFQ-2026-0001',
  rfqTitle: 'Networking Gear',
  vendorId: 'ven-1',
  vendorName: 'Apex Supplies',
  quotationNumber: 'QT-2026-0001',
  status: 'DRAFT',
  currency: 'USD',
  subtotal: 200,
  taxAmount: 10,
  shippingAmount: 5,
  totalAmount: 215,
  validUntil: '2026-12-30',
  leadTimeDays: 10,
  paymentTerms: 'Net 30',
  warrantyTerms: '1 Year',
  submissionNotes: '',
  isLate: false,
  version: 1,
  createdAt: '2026-11-01T12:00:00Z',
  updatedAt: '2026-11-01T12:00:00Z',
  lines: [
    {
      id: 'ql-1',
      rfqLineId: 'line-1',
      rfqLineDescription: 'Switch 48p',
      unitPrice: 100,
      quantity: 2,
      lineTotal: 200,
      leadTimeDays: 10,
      partNumber: 'SW-48',
      manufacturer: 'NetCo',
      notes: '',
    },
  ],
};

describe('QuotationEditorView Accessible Submit Confirmation', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContextModule, 'useAuth').mockReturnValue({
      user: {
        id: 'usr-ven',
        organizationId: 'org-1',
        email: 'vendor@apexsupplies.com',
        firstName: 'Victor',
        lastName: 'Vendor',
        roles: ['VENDOR_USER'],
        status: 'ACTIVE',
        mfaEnabled: false,
      },
      organizations: [],
      currentOrg: { id: 'org-1', code: 'ACME', name: 'Acme', baseCurrency: 'USD', status: 'ACTIVE' },
      loading: false,
      login: vi.fn(),
      verifyMfa: vi.fn(),
      logout: vi.fn(),
      selectOrganization: vi.fn(),
      hasRole: (role: string) => role === 'VENDOR_USER',
    });

    vi.mocked(quotationApi.getById).mockResolvedValue(draftQuote);
    vi.mocked(rfqApi.getById).mockResolvedValue(rfqStub);
  });

  it('opens ConfirmDialog instead of window.confirm and submits quotation on confirm', async () => {
    const confirmSpy = vi.spyOn(window, 'confirm');
    vi.mocked(quotationApi.submit).mockResolvedValue({ ...draftQuote, status: 'SUBMITTED' });

    render(
      <MemoryRouter initialEntries={['/quotations/qt-1']}>
        <Routes>
          <Route path="/quotations/:id" element={<QuotationEditorView />} />
        </Routes>
      </MemoryRouter>,
    );

    const submitTrigger = await screen.findByRole('button', { name: /Submit Quotation/i });
    expect(screen.getByText('$215.00')).toBeDefined();

    fireEvent.click(submitTrigger);

    expect(confirmSpy).not.toHaveBeenCalled();
    expect(await screen.findByRole('dialog')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: 'Submit Sealed Bid' }));

    await waitFor(() => expect(quotationApi.submit).toHaveBeenCalledWith('qt-1'));
    expect(
      await screen.findByText('Quotation submitted successfully! It is now sealed for evaluation.'),
    ).toBeDefined();
  });
});
