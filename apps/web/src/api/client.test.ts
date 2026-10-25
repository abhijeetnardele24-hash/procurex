import { describe, it, expect, vi, beforeEach } from 'vitest';
import { apiFetch, ApiException } from './client';

describe('ProcureX API Client', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('injects X-Organization-Id header from localStorage when available', async () => {
    localStorage.setItem('px_tenant_id', 'org-test-uuid-123');

    const headers = new Headers({ 'content-type': 'application/json' });
    const mockFetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      headers,
      json: () => Promise.resolve({ success: true }),
    });
    globalThis.fetch = mockFetch;

    const res = await apiFetch<{ success: boolean }>('/api/v1/test');
    expect(res.success).toBe(true);

    const callArgs = mockFetch.mock.calls[0];
    const sentHeaders = callArgs[1].headers as Headers;
    expect(sentHeaders.get('X-Organization-Id')).toBe('org-test-uuid-123');
  });

  it('throws typed ApiException when backend returns error response', async () => {
    const errorBody = {
      code: 'VALIDATION_FAILED',
      message: 'Field quantity must be strictly greater than zero.',
      fieldErrors: [{ field: 'quantity', message: 'Must be > 0' }],
    };

    const headers = new Headers({ 'content-type': 'application/json' });
    const mockFetch = vi.fn().mockResolvedValue({
      ok: false,
      status: 400,
      headers,
      json: () => Promise.resolve(errorBody),
    });
    globalThis.fetch = mockFetch;

    await expect(apiFetch('/api/v1/requisitions')).rejects.toThrow(ApiException);
    try {
      await apiFetch('/api/v1/requisitions');
    } catch (err: any) {
      expect(err.code).toBe('VALIDATION_FAILED');
      expect(err.status).toBe(400);
      expect(err.fieldErrors.length).toBe(1);
    }
  });

  it('handles empty 204 No Content responses correctly', async () => {
    const mockFetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 204,
      headers: new Headers(),
    });
    globalThis.fetch = mockFetch;

    const res = await apiFetch('/api/v1/delegations/1/revoke', { method: 'POST' });
    expect(res).toEqual({});
  });
});
