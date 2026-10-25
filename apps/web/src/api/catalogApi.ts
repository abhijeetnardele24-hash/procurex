import { apiFetch } from './client';
import { Category, UnitOfMeasure } from '../types';

export const catalogApi = {
  listCategories: () => apiFetch<Category[]>('/api/v1/categories'),

  createCategory: (payload: { parentId?: string | null; code: string; name: string; description?: string }) =>
    apiFetch<Category>('/api/v1/categories', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  updateCategoryStatus: (id: string, status: 'ACTIVE' | 'INACTIVE') =>
    apiFetch<Category>(`/api/v1/categories/${id}/status`, {
      method: 'PUT',
      body: JSON.stringify({ status }),
    }),

  listUnitsOfMeasure: () => apiFetch<UnitOfMeasure[]>('/api/v1/units-of-measure'),

  createUnitOfMeasure: (payload: { code: string; name: string; description?: string; allowFractions: boolean }) =>
    apiFetch<UnitOfMeasure>('/api/v1/units-of-measure', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
};
