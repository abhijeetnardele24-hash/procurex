import '@testing-library/jest-dom/vitest';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { AdminDataCenterView } from './AdminDataCenterView';
import { adminDataApi } from '../../api/adminDataApi';

vi.mock('../../api/adminDataApi', () => ({
  adminDataApi: {
    getSummary: vi.fn(),
    getRecords: vi.fn(),
  },
}));

describe('AdminDataCenterView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(adminDataApi.getSummary).mockResolvedValue({
      entities: [
        { entity: 'USERS', label: 'Users', totalCount: 4 },
        { entity: 'VENDORS', label: 'Vendors', totalCount: 7 },
      ],
    });
    vi.mocked(adminDataApi.getRecords).mockImplementation(async (entity) => ({
      entity,
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      content: [
        entity === 'VENDORS'
          ? {
            id: 'v-1',
            code: 'VND-001',
            title: 'Apex Industrial Supply',
            subtitle: 'sales@apex.io',
            status: 'APPROVED',
            createdAt: '2026-11-29T00:00:00Z',
            metadata: {} as Record<string, string>,
          }
          : {
            id: 'u-1',
            code: 'admin@procurex.io',
            title: 'Ada Admin',
            subtitle: 'ADMINISTRATOR',
            status: 'ACTIVE',
            createdAt: '2026-11-29T00:00:00Z',
            metadata: { mfaEnabled: 'true' } as Record<string, string>,
          },
      ],
    }));
  });

  it('renders tenant entity summary cards and switches entities', async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter>
        <AdminDataCenterView />
      </MemoryRouter>,
    );

    expect(await screen.findByText('Ada Admin')).toBeInTheDocument();
    expect(screen.getByText('Users')).toBeInTheDocument();
    expect(screen.getByText('Vendors')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: /Vendors/i }));

    await waitFor(() => {
      expect(adminDataApi.getRecords).toHaveBeenCalledWith('VENDORS', '', 0, 20);
    });
    expect(await screen.findByText('Apex Industrial Supply')).toBeInTheDocument();
  });
});
