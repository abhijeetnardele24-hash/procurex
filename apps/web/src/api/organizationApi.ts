import { apiFetch } from './client';
import { Department, Location, User, Delegation, Organization } from '../types';

export const organizationApi = {
  getOrganization: () => apiFetch<Organization>('/api/v1/organization'),

  listDepartments: () => apiFetch<Department[]>('/api/v1/departments'),

  createDepartment: (code: string, name: string) =>
    apiFetch<Department>('/api/v1/departments', {
      method: 'POST',
      body: JSON.stringify({ code, name }),
    }),

  listLocations: () => apiFetch<Location[]>('/api/v1/locations'),

  createLocation: (code: string, name: string) =>
    apiFetch<Location>('/api/v1/locations', {
      method: 'POST',
      body: JSON.stringify({ code, name }),
    }),

  listUsers: () => apiFetch<User[]>('/api/v1/users'),

  inviteUser: async (payload: { email: string; firstName: string; lastName: string; roles: string[]; departmentId?: string }) => {
    const res = await apiFetch<{
      invitation?: { id: string };
      invitationId?: string;
      invitationToken?: string;
      token?: string;
      status?: string;
    }>('/api/v1/users/invite', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
    return {
      invitationId: res.invitation?.id ?? res.invitationId ?? '',
      status: res.status ?? 'QUEUED',
      token: res.invitationToken ?? res.token,
    };
  },

  listDelegations: () => apiFetch<Delegation[]>('/api/v1/delegations'),

  createDelegation: (payload: {
    delegateUserId: string;
    startDate: string;
    endDate: string;
    reason: string;
    roles: string[];
  }) =>
    apiFetch<Delegation>('/api/v1/delegations', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  revokeDelegation: (id: string) =>
    apiFetch<void>(`/api/v1/delegations/${id}`, {
      method: 'DELETE',
    }),
};
