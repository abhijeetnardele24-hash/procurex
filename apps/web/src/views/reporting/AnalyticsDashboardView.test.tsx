import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { reportingApi } from '../../api/reportingApi';
import { AnalyticsDashboardView } from './AnalyticsDashboardView';

vi.mock('../../api/reportingApi', () => ({
  reportingApi: {
    getDashboardMetrics: vi.fn(),
    getProcurementSummary: vi.fn(),
    generateExportToken: vi.fn(),
    getDownloadUrl: vi.fn(),
  },
}));

describe('AnalyticsDashboardView Metric Honesty', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(reportingApi.getProcurementSummary).mockResolvedValue([]);
  });

  it('renders an honest placeholder instead of hardcoded 99.2 when complianceRate is absent', async () => {
    vi.mocked(reportingApi.getDashboardMetrics).mockResolvedValue({
      role: 'ADMINISTRATOR',
      summaryCounters: {
        totalPurchaseSpend: 1200,
        activeVendors: 3,
        issuedOrders: 2,
        completedOrders: 1,
      },
      categoryBreakdown: [],
      departmentBreakdown: [],
      recentActivities: [],
    });

    render(<AnalyticsDashboardView />);

    expect(await screen.findByText('Policy Compliance Rate')).toBeDefined();
    expect(screen.queryByText(/99\.2/)).toBeNull();
    expect(screen.getByText('—')).toBeDefined();
  });

  it('renders an honest placeholder instead of hardcoded 1.4 when averageQueueAgingDays is absent', async () => {
    vi.mocked(reportingApi.getDashboardMetrics).mockResolvedValue({
      role: 'APPROVER',
      summaryCounters: {
        pendingReviewsCount: 4,
        decidedThisMonth: 7,
      },
      categoryBreakdown: [],
      departmentBreakdown: [],
      recentActivities: [],
    });

    render(<AnalyticsDashboardView />);

    expect(await screen.findByText('Average Queue Aging')).toBeDefined();
    expect(screen.queryByText(/1\.4/)).toBeNull();
    expect(screen.getByText('—')).toBeDefined();
    expect(screen.queryByText(/FR-RPT-/)).toBeNull();
  });
});
