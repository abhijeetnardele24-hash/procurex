import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { apiFetch, ApiException, isServiceUnavailableError } from './client';

describe('ProcureX API Client', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.useRealTimers();
    localStorage.clear();
  });

  afterEach(() => {
    vi.useRealTimers();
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

  it('throws NETWORK_ERROR (status 0) when fetch rejects with a network failure', async () => {
    globalThis.fetch = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));

    let caught: unknown;
    try {
      await apiFetch('/api/v1/requisitions');
    } catch (err) {
      caught = err;
    }

    expect(caught).toBeInstanceOf(ApiException);
    expect((caught as ApiException).status).toBe(0);
    expect((caught as ApiException).code).toBe('NETWORK_ERROR');
    expect(isServiceUnavailableError(caught)).toBe(true);
  });

  it('throws REQUEST_TIMEOUT (504) when request exceeds timeout budget', async () => {
    globalThis.fetch = vi.fn((_url, init) => {
      return new Promise<Response>((_resolve, reject) => {
        const signal = init?.signal as AbortSignal;
        signal?.addEventListener('abort', () => {
          reject(new DOMException('The operation was aborted.', 'AbortError'));
        });
      });
    });

    let caught: unknown;
    try {
      await apiFetch('/api/v1/requisitions', { timeoutMs: 15 });
    } catch (err) {
      caught = err;
    }

    expect(caught).toBeInstanceOf(ApiException);
    expect((caught as ApiException).status).toBe(504);
    expect((caught as ApiException).code).toBe('REQUEST_TIMEOUT');
    expect(isServiceUnavailableError(caught)).toBe(true);
  });

  it('clears tenant storage and dispatches px:session-expired on 401 from protected endpoints', async () => {
    localStorage.setItem('px_tenant_id', 'org-1');
    const listener = vi.fn();
    window.addEventListener('px:session-expired', listener);

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: false,
      status: 401,
      statusText: 'Unauthorized',
      headers: new Headers({ 'content-type': 'application/json' }),
      json: () => Promise.resolve({ message: 'Session expired' }),
    });

    await expect(apiFetch('/api/v1/requisitions')).rejects.toThrow(ApiException);
    expect(localStorage.getItem('px_tenant_id')).toBeNull();
    expect(listener).toHaveBeenCalledTimes(1);

    window.removeEventListener('px:session-expired', listener);
  });
});
