import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as AuthContextModule from '../../context/AuthContext';
import { approvalApi } from '../../api/approvalApi';
import { PendingApprovalTask } from '../../types';
import { ApprovalInboxView } from './ApprovalInboxView';

vi.mock('../../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

vi.mock('../../api/approvalApi', () => ({
  approvalApi: {
    getPendingTasks: vi.fn(),
    getOverdueTasks: vi.fn(),
    recordDecision: vi.fn(),
  },
}));

const pendingTask: PendingApprovalTask = {
  taskId: 'task-1',
  instanceId: 'inst-1',
  requisitionId: 'req-1',
  requisitionNumber: 'REQ-2026-0010',
  requisitionTitle: 'Cloud Hardware',
  requesterName: 'Rachel Requester',
  totalAmount: 1500,
  currency: 'USD',
  stepOrder: 1,
  stepName: 'Department Review',
  approverRole: 'APPROVER',
  dueDate: '2026-12-20T00:00:00Z',
  overdue: false,
};

describe('ApprovalInboxView Role Gate & Decision Modal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(approvalApi.getPendingTasks).mockResolvedValue([pendingTask]);
    vi.mocked(approvalApi.getOverdueTasks).mockResolvedValue([]);
  });

  const mockRole = (role: string) => {
    vi.spyOn(AuthContextModule, 'useAuth').mockReturnValue({
      user: {
        id: 'usr-1',
        organizationId: 'org-1',
        email: 'user@procurex.io',
        firstName: 'Test',
        lastName: 'User',
        roles: [role],
        status: 'ACTIVE',
        mfaEnabled: false,
      },
      organizations: [],
      currentOrg: { id: 'org-1', code: 'ACME', name: 'Acme', baseCurrency: 'USD', status: 'ACTIVE' },
      loading: false,
      login: vi.fn(),
      verifyMfa: vi.fn(),
      logout: vi.fn(),
      selectOrganization: vi.fn(),
      hasRole: (r: string) => r === role || role === 'ADMINISTRATOR',
    });
  };

  it('hides Manage Approval Rules link for APPROVER and enforces mandatory comment on Return', async () => {
    mockRole('APPROVER');

    render(
      <MemoryRouter>
        <ApprovalInboxView />
      </MemoryRouter>,
    );

    expect(await screen.findByText('REQ-2026-0010')).toBeDefined();
    expect(screen.queryByRole('link', { name: 'Manage Approval Rules' })).toBeNull();

    fireEvent.click(screen.getByTitle('Return for Correction'));
    expect(await screen.findByRole('dialog')).toBeDefined();

    const confirmBtn = screen.getByRole('button', { name: 'Confirm RETURN' }) as HTMLButtonElement;
    expect(confirmBtn.disabled).toBe(true);

    fireEvent.change(screen.getByLabelText(/Comments/i), {
      target: { value: 'Please attach vendor quote.' },
    });
    expect(confirmBtn.disabled).toBe(false);
  });

  it('shows Manage Approval Rules link for ADMINISTRATOR', async () => {
    mockRole('ADMINISTRATOR');

    render(
      <MemoryRouter>
        <ApprovalInboxView />
      </MemoryRouter>,
    );

    expect(await screen.findByRole('link', { name: 'Manage Approval Rules' })).toBeDefined();
  });
});
