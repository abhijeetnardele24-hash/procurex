import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { NotificationDropdown } from '../../components/layout/NotificationDropdown';
import { RequisitionListView } from '../requisitions/RequisitionListView';
import { VendorDirectoryView } from '../vendors/VendorDirectoryView';

vi.mock('../../context/AuthContext', () => {
  const mockAuth = {
    user: {
      id: 'app-user-1',
      email: 'approver@procurex.io',
      fullName: 'Ava Approver',
      roles: ['APPROVER'],
      organizationId: 'org-1',
    },
    hasRole: (role: string) => role === 'APPROVER',
  };
  return {
    useAuth: () => mockAuth,
    useOptionalAuth: () => mockAuth,
  };
});

vi.mock('../../api/requisitionApi', () => ({
  requisitionApi: {
    search: vi.fn().mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
    }),
  },
}));

vi.mock('../../api/departmentApi', () => ({
  departmentApi: {
    list: vi.fn().mockResolvedValue([]),
  },
}));

vi.mock('../../api/vendorApi', () => ({
  vendorApi: {
    listVendors: vi.fn().mockResolvedValue([]),
  },
}));

vi.mock('../../api/notificationApi', () => ({
  notificationApi: {
    getUnreadCount: vi.fn().mockResolvedValue({ unreadCount: 1 }),
    getNotifications: vi.fn().mockResolvedValue({
      content: [
        {
          id: 'notif-1',
          userId: 'app-user-1',
          title: 'Approval Task Assigned',
          message: 'Requisition REQ-2026-00002 requires your approval.',
          eventType: 'APPROVAL_TASK_ASSIGNED',
          referenceType: 'REQUISITION',
          referenceId: 'req-123',
          link: '/requisitions/req-123',
          read: false,
          createdAt: new Date().toISOString(),
        },
      ],
      totalElements: 1,
      totalPages: 1,
    }),
    markAsRead: vi.fn().mockResolvedValue(undefined),
    markAllAsRead: vi.fn().mockResolvedValue(undefined),
  },
}));

describe('Approver RBAC UI & Scoped Notification Links', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('hides Create Requisition button on RequisitionListView for APPROVER', async () => {
    render(
      <MemoryRouter>
        <RequisitionListView />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.queryByText(/Create Requisition/i)).toBeNull();
    });
  });

  it('hides Invite new vendor button on VendorDirectoryView for APPROVER', async () => {
    render(
      <MemoryRouter>
        <VendorDirectoryView />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.queryByText(/Invite new vendor/i)).toBeNull();
      expect(screen.queryByText(/Invite supplier/i)).toBeNull();
    });
  });

  it('renders navigable Open link inside NotificationDropdown', async () => {
    render(<NotificationDropdown />);

    const bellButton = screen.getByRole('button', { name: /Notifications/i });
    fireEvent.click(bellButton);

    const openLink = await screen.findByRole('link', { name: /Open/i });
    expect(openLink.getAttribute('href')).toBe('/requisitions/req-123');
  });
});
