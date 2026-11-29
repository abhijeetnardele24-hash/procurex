import { ApiException } from '../../api/client';

export const PASSWORD_POLICY_GUIDANCE =
  'Minimum 12 characters with at least one uppercase letter, lowercase letter, digit, and special character.';

interface ApiErrorShape {
  status: number;
  code?: string;
  message?: string;
}

function asApiError(err: unknown): ApiErrorShape | null {
  if (err instanceof ApiException) {
    return err;
  }
  if (err && typeof err === 'object' && 'status' in err && typeof (err as { status: unknown }).status === 'number') {
    const e = err as { status: number; code?: unknown; message?: unknown };
    return {
      status: e.status,
      code: typeof e.code === 'string' ? e.code : undefined,
      message: typeof e.message === 'string' ? e.message : undefined,
    };
  }
  return null;
}

/**
 * Mirrors backend PasswordService complexity requirements client-side before submission.
 */
export function validatePasswordPolicy(password: string): string | null {
  if (!password || password.length < 12) {
    return 'Password must be at least 12 characters long.';
  }
  if (!/[A-Z]/.test(password)) {
    return 'Password must contain at least one uppercase letter.';
  }
  if (!/[a-z]/.test(password)) {
    return 'Password must contain at least one lowercase letter.';
  }
  if (!/[0-9]/.test(password)) {
    return 'Password must contain at least one number.';
  }
  if (!/[^a-zA-Z0-9]/.test(password)) {
    return 'Password must contain at least one special character.';
  }
  return null;
}

/**
 * Returns a non-enumerating error message safe to display on the login screen.
 */
export function getSafeLoginErrorMessage(err: unknown): string {
  const apiErr = asApiError(err);
  if (apiErr) {
    if (apiErr.status === 429 || apiErr.code === 'ACCOUNT_LOCKED') {
      return 'Too many sign-in attempts. Please wait a few minutes and try again.';
    }
    if (apiErr.status === 401 || apiErr.status === 403 || apiErr.code === 'INVALID_CREDENTIALS') {
      return 'Invalid email or password. Please check your credentials and try again.';
    }
    if (apiErr.status === 0 || apiErr.status === 502 || apiErr.status === 503 || apiErr.status === 504) {
      return 'Service temporarily unavailable. If the server is starting up, please retry in a moment.';
    }
  }
  const msg = err instanceof Error ? err.message : '';
  if (msg.toLowerCase().includes('fetch') || msg.toLowerCase().includes('network') || msg.toLowerCase().includes('timed out')) {
    return 'Unable to reach authentication service. Please check your connection and try again.';
  }
  return 'Invalid email or password. Please check your credentials and try again.';
}

/**
 * Maps token-based onboarding/reset failures without exposing raw tokens or internals.
 */
export function getSafeTokenErrorMessage(err: unknown, flow: 'invitation' | 'reset', rawToken?: string): string {
  const defaultMsg =
    flow === 'invitation'
      ? 'This invitation link is invalid, expired, or has already been used. Ask your administrator for a fresh invitation.'
      : 'This password reset link is invalid, expired, or has already been used. Please request a new reset link.';

  const apiErr = asApiError(err);
  if (apiErr) {
    if (apiErr.status === 429) {
      return 'Too many requests. Please wait a moment before trying again.';
    }
    const lower = (apiErr.message || '').toLowerCase();
    if (lower.includes('expired') || lower.includes('invalid') || lower.includes('used') || lower.includes('not found')) {
      return defaultMsg;
    }
    if (apiErr.status === 400 && apiErr.message && (!rawToken || !apiErr.message.includes(rawToken))) {
      return apiErr.message;
    }
  }
  return defaultMsg;
}

/**
 * Maps MFA verification failures across invalid, expired, and rate-limited states.
 */
export function getSafeMfaErrorMessage(err: unknown): string {
  const apiErr = asApiError(err);
  if (apiErr) {
    if (apiErr.status === 429 || apiErr.code === 'ACCOUNT_LOCKED') {
      return 'Too many verification attempts. Please wait before trying again or return to sign in.';
    }
    const lower = (apiErr.message || '').toLowerCase();
    if (lower.includes('expired') || lower.includes('session')) {
      return 'Your verification challenge has expired. Please sign in again.';
    }
    if (apiErr.status === 401 || apiErr.status === 400) {
      return 'Invalid verification or recovery code. Check the 6-digit code or enter an unused recovery code.';
    }
    if (apiErr.status === 0 || apiErr.status >= 500) {
      return 'Verification service temporarily unavailable. Please retry in a moment.';
    }
  }
  return 'Verification failed. Please check your code and try again.';
}
