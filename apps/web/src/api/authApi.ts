import { apiFetch } from './client';
import { User, Organization } from '../types';

export interface LoginResponse {
  mfaRequired: boolean;
  userId: string;
  email: string;
  roles: string[];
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

  verifyMfa: (userId: string, code: string) =>
    apiFetch<LoginResponse>('/api/v1/auth/mfa/challenge', {
      method: 'POST',
      body: JSON.stringify({ userId, code }),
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

  getMe: () => apiFetch<{ user: User; organizations: Organization[] }>('/api/v1/auth/me'),

  logout: () =>
    apiFetch<{ message: string }>('/api/v1/auth/logout', {
      method: 'POST',
    }),
};
