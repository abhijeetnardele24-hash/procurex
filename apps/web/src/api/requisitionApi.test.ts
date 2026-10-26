import { beforeEach, describe, expect, it, vi } from 'vitest';
import { requisitionApi } from './requisitionApi';

describe('requisitionApi', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('validates a requisition with the POST contract exposed by the API', async () => {
    const mockFetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      headers: new Headers({ 'content-type': 'application/json' }),
      json: () => Promise.resolve({ valid: true, errors: [], warnings: [] }),
    });
    globalThis.fetch = mockFetch;

    await requisitionApi.validate('req-123');

    expect(mockFetch).toHaveBeenCalledWith(
      '/api/v1/requisitions/req-123/validate',
      expect.objectContaining({ method: 'POST' })
    );
  });

  it('calculates totals using the backend calculate-totals route', async () => {
    const mockFetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      headers: new Headers({ 'content-type': 'application/json' }),
      json: () => Promise.resolve({ lineTotals: [], grandTotal: 30 }),
    });
    globalThis.fetch = mockFetch;

    await requisitionApi.calculateTotals([
      { lineNumber: 1, quantity: 3, estimatedUnitPrice: 10 },
    ]);

    expect(mockFetch).toHaveBeenCalledWith(
      '/api/v1/requisitions/calculate-totals',
      expect.objectContaining({ method: 'POST' })
    );
  });
});
