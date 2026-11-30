import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { VendorScorecardView } from './VendorScorecardView';
import { performanceApi } from '../../api/performanceApi';
import { useAuth } from '../../context/AuthContext';

vi.mock('../../api/performanceApi', () => ({
  performanceApi: {
    getMyScorecards: vi.fn(),
    getTrends: vi.fn(),
    createReview: vi.fn(),
    publishReview: vi.fn(),
  },
}));

vi.mock('../../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

describe('VendorScorecardView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(useAuth).mockReturnValue({
      user: {
        id: 'u-vendor',
        organizationId: 'org-1',
        email: 'vendor@apexsupplies.com',
        firstName: 'Victor',
        lastName: 'Vendor',
        roles: ['VENDOR_USER'],
        mfaEnabled: false,
        status: 'ACTIVE',
      },
      organizations: [],
      currentOrg: null,
      loading: false,
      serviceUnavailable: false,
      sessionExpired: false,
      hasRole: (role: string) => role === 'VENDOR_USER',
      login: vi.fn(),
      verifyMfa: vi.fn(),
      logout: vi.fn(),
      selectOrganization: vi.fn(),
      retryAuth: vi.fn(),
    });
  });

  it('links Back to Vendor Profile (/vendors/me) and renders N/A when no scorecards exist', async () => {
    vi.mocked(performanceApi.getMyScorecards).mockResolvedValue([]);

    render(
      <MemoryRouter>
        <VendorScorecardView />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('Vendor Performance Scorecard')).toBeDefined();
    });

    const backLink = screen.getByText('Back to Vendor Profile').closest('a');
    expect(backLink?.getAttribute('href')).toBe('/vendors/me');

    const naLabels = screen.getAllByText('N/A');
    // 1 overall rating + 5 evaluation dimensions = 6 N/A indicators
    expect(naLabels.length).toBeGreaterThanOrEqual(6);
    expect(screen.queryByText('0 / 100')).toBeNull();
  });
});
