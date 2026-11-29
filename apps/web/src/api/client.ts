// =============================================================================
// ProcureX API Client with CSRF, Tenant Isolation, Timeout & Session Handling
// =============================================================================

export const DEFAULT_REQUEST_TIMEOUT_MS = 25_000;

function getCookie(name: string): string | null {
  const match = document.cookie.match(new RegExp('(^|;\\s*)(' + name + ')=([^;]*)'));
  return match ? decodeURIComponent(match[3]) : null;
}

export interface ApiError {
  code: string;
  message: string;
  fieldErrors?: Array<{ field: string; message: string }>;
  status: number;
}

export class ApiException extends Error {
  code: string;
  status: number;
  fieldErrors: Array<{ field: string; message: string }>;

  constructor(status: number, message: string, code = 'ERROR', fieldErrors: Array<{ field: string; message: string }> = []) {
    super(message);
    this.name = 'ApiException';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }
}

export function isServiceUnavailableError(err: unknown): boolean {
  if (!err || typeof err !== 'object') return false;
  const candidate = err as { status?: unknown; code?: unknown };
  const status = typeof candidate.status === 'number' ? candidate.status : -1;
  const code = typeof candidate.code === 'string' ? candidate.code : '';
  return (
    status === 0 ||
    status === 502 ||
    status === 503 ||
    status === 504 ||
    code === 'NETWORK_ERROR' ||
    code === 'REQUEST_TIMEOUT'
  );
}

const SESSION_EVENT_IGNORED_PATHS = [
  '/api/v1/auth/login',
  '/api/v1/auth/mfa/challenge',
  '/api/v1/auth/forgot-password',
  '/api/v1/auth/reset-password',
  '/api/v1/auth/invitations/accept',
  '/api/v1/auth/me',
];

export interface ApiRequestOptions extends RequestInit {
  timeoutMs?: number;
}

export async function apiFetch<T>(endpoint: string, options: ApiRequestOptions = {}): Promise<T> {
  const { timeoutMs = DEFAULT_REQUEST_TIMEOUT_MS, signal: externalSignal, ...fetchOptions } = options;
  const headers = new Headers(fetchOptions.headers || {});

  // Set CSRF token for mutating requests
  if (fetchOptions.method && !['GET', 'HEAD', 'OPTIONS'].includes(fetchOptions.method.toUpperCase())) {
    const xsrfToken = getCookie('XSRF-TOKEN');
    if (xsrfToken) {
      headers.set('X-XSRF-TOKEN', xsrfToken);
    }
  }

  // Set Active Tenant Header from localStorage if present
  const currentOrgId = localStorage.getItem('px_tenant_id');
  if (currentOrgId && !headers.has('X-Organization-Id')) {
    headers.set('X-Organization-Id', currentOrgId);
  }

  // Default JSON Content-Type if body is not FormData
  if (!(fetchOptions.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  const controller = new AbortController();
  let timedOut = false;
  const timeoutHandle =
    timeoutMs > 0
      ? window.setTimeout(() => {
          timedOut = true;
          controller.abort();
        }, timeoutMs)
      : undefined;

  const forwardAbort = () => controller.abort();
  if (externalSignal) {
    if (externalSignal.aborted) {
      controller.abort();
    } else {
      externalSignal.addEventListener('abort', forwardAbort, { once: true });
    }
  }

  let response: Response;
  try {
    response = await fetch(endpoint, {
      ...fetchOptions,
      headers,
      credentials: 'include',
      signal: controller.signal,
    });
  } catch (err: unknown) {
    if (timedOut || (err instanceof DOMException && err.name === 'AbortError' && timedOut)) {
      throw new ApiException(
        504,
        'The server took too long to respond. If the service is waking up, please wait a moment and retry.',
        'REQUEST_TIMEOUT',
      );
    }
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw err;
    }
    throw new ApiException(
      0,
      'Unable to reach ProcureX services. Please verify your network connection or retry shortly.',
      'NETWORK_ERROR',
    );
  } finally {
    if (timeoutHandle !== undefined) {
      window.clearTimeout(timeoutHandle);
    }
    if (externalSignal) {
      externalSignal.removeEventListener('abort', forwardAbort);
    }
  }

  if (response.status === 204) {
    return (null as unknown) as T;
  }

  let data: any;
  const contentType = response.headers?.get?.('content-type') || '';
  if (contentType.includes('application/json')) {
    try {
      data = await response.json();
    } catch {
      data = null;
    }
  } else {
    data = await response.text();
  }

  if (!response.ok) {
    if (response.status === 401 && !SESSION_EVENT_IGNORED_PATHS.some((p) => endpoint.startsWith(p))) {
      localStorage.removeItem('px_tenant_id');
      window.dispatchEvent(new CustomEvent('px:session-expired'));
    }

    const errorMsg = data?.message || response.statusText || 'Request failed';
    const errorCode = data?.code || 'ERROR';
    const fieldErrors = data?.fieldErrors || [];
    throw new ApiException(response.status, errorMsg, errorCode, fieldErrors);
  }

  return data as T;
}
