import { apiFetch } from './client';

export interface CategorySpend {
  categoryName: string;
  totalAmount: number;
  orderCount: number;
}

export interface DepartmentSpend {
  departmentName: string;
  totalAmount: number;
  orderCount: number;
}

export interface RecentActivity {
  type: string;
  description: string;
  timestamp: string;
  status: string;
}

export interface DashboardMetrics {
  role: string;
  summaryCounters: Record<string, any>;
  categoryBreakdown: CategorySpend[];
  departmentBreakdown: DepartmentSpend[];
  recentActivities: RecentActivity[];
}

export interface ProcurementSummaryRow {
  id: string;
  referenceNumber: string;
  title: string;
  entityType: string;
  departmentName: string;
  categoryName: string;
  vendorName: string;
  amount: number;
  currency: string;
  status: string;
  createdAt: string;
}

export interface ExportTokenResponse {
  exportToken: string;
  fileName: string;
  rowCount: number;
  expiresAt: string;
  downloadUrl: string;
}

export interface ExportFilterPayload {
  reportType?: string;
  startDate?: string;
  endDate?: string;
  status?: string;
}

export const reportingApi = {
  getDashboardMetrics: async (): Promise<DashboardMetrics> => {
    return apiFetch<DashboardMetrics>('/api/v1/reports/dashboard-metrics');
  },

  getProcurementSummary: async (status?: string): Promise<ProcurementSummaryRow[]> => {
    const query = status ? `?status=${encodeURIComponent(status)}` : '';
    return apiFetch<ProcurementSummaryRow[]>(`/api/v1/reports/procurement-summary${query}`);
  },

  exportCsv: async (payload: ExportFilterPayload): Promise<ExportTokenResponse> => {
    return apiFetch<ExportTokenResponse>('/api/v1/reports/export/csv', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },
};
