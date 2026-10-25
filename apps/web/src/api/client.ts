// =============================================================================
// ProcureX API Client with CSRF, Tenant Isolation & Error Handling
// =============================================================================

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

  constructor(status: number, message: string, code = 'ERROR', fieldErrors = []) {
    super(message);
    this.name = 'ApiException';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }
}

export async function apiFetch<T>(endpoint: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers || {});

  // Set CSRF token for mutating requests
  if (options.method && !['GET', 'HEAD', 'OPTIONS'].includes(options.method.toUpperCase())) {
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
  if (!(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  const response = await fetch(endpoint, {
    ...options,
    headers,
    credentials: 'include',
  });

  if (response.status === 204) {
    return {} as T;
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
    const errorMsg = data?.message || response.statusText || 'Request failed';
    const errorCode = data?.code || 'ERROR';
    const fieldErrors = data?.fieldErrors || [];
    throw new ApiException(response.status, errorMsg, errorCode, fieldErrors);
  }

  return data as T;
}
