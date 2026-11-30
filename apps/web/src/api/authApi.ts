import { apiFetch } from './client';
import { User, Organization } from '../types';

export interface LoginResponse {
  mfaRequired: boolean;
  mfaEnrollmentRequired?: boolean;
  challengeToken?: string;
  userId?: string;
  email?: string;
  roles?: string[];
  message: string;
  sessionToken?: string;
  organizationId?: string;
  organizations?: Organization[];
}

export const authApi = {
  login: (email: string, password: string) =>
    apiFetch<LoginResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    }),

  verifyMfa: (challengeToken: string, code: string) =>
    apiFetch<LoginResponse>('/api/v1/auth/mfa/challenge', {
      method: 'POST',
      body: JSON.stringify({ challengeToken, code }),
    }),

  forgotPassword: (email: string) =>
    apiFetch<{ message: string }>('/api/v1/auth/forgot-password', {
      method: 'POST',
      body: JSON.stringify({ email }),
    }),

  resetPassword: (token: string, newPassword: string) =>
    apiFetch<{ message: string }>('/api/v1/auth/reset-password', {
      method: 'POST',
      body: JSON.stringify({ token, newPassword }),
    }),

  acceptInvitation: (token: string, firstName: string, lastName: string, password: string) =>
    apiFetch<{ message: string; userId: string }>('/api/v1/auth/invitations/accept', {
      method: 'POST',
      body: JSON.stringify({ token, firstName, lastName, password }),
    }),

  getMe: () => apiFetch<User>('/api/v1/auth/me'),

  logout: () =>
    apiFetch<{ message: string }>('/api/v1/auth/logout', {
      method: 'POST',
    }),

  changePassword: (currentPassword: string, newPassword: string) =>
    apiFetch<{ message: string }>('/api/v1/auth/change-password', {
      method: 'POST',
      body: JSON.stringify({ currentPassword, newPassword }),
    }),

  enrollMfa: () =>
    apiFetch<{ secretKey: string; otpAuthUrl: string; recoveryCodes: string[] }>('/api/v1/auth/mfa/enroll', {
      method: 'POST',
    }),

  confirmMfa: (code: string) =>
    apiFetch<{ message: string }>('/api/v1/auth/mfa/confirm', {
      method: 'POST',
      body: JSON.stringify({ code }),
    }),

  disableMfa: (currentPassword: string) =>
    apiFetch<{ message: string }>('/api/v1/auth/mfa/disable', {
      method: 'POST',
      body: JSON.stringify({ currentPassword }),
    }),

  regenerateRecoveryCodes: (currentPassword: string) =>
    apiFetch<{ recoveryCodes: string[] }>('/api/v1/auth/mfa/recovery-codes/regenerate', {
      method: 'POST',
      body: JSON.stringify({ currentPassword }),
    }),

  getSessions: () =>
    apiFetch<Array<{
      id: string;
      ipAddress: string;
      userAgent: string;
      createdAt: string;
      lastActivityAt: string;
      expiresAt: string;
      isCurrent: boolean;
    }>>('/api/v1/auth/sessions'),

  revokeSession: (id: string) =>
    apiFetch<{ message: string }>(`/api/v1/auth/sessions/${id}`, {
      method: 'DELETE',
    }),

  revokeAllSessions: () =>
    apiFetch<{ message: string }>('/api/v1/auth/sessions/revoke-all', {
      method: 'POST',
    }),

  revokeOtherSessions: () =>
    apiFetch<{ message: string }>('/api/v1/auth/sessions/revoke-others', {
      method: 'POST',
    }),
};
