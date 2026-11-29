import { render, screen, waitFor, cleanup } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest';
import { ModalDialog } from '../components/common/ModalDialog';
import { StatusBadge } from '../components/common/StatusBadge';
import { NotificationDropdown } from '../components/layout/NotificationDropdown';
import { RequisitionListView } from './requisitions/RequisitionListView';
import { CatalogView } from './catalog/CatalogView';
import { NotFoundView } from './error/NotFoundView';
import { notificationApi } from '../api/notificationApi';
import { requisitionApi } from '../api/requisitionApi';
import { organizationApi } from '../api/organizationApi';
import { catalogApi } from '../api/catalogApi';

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    user: { id: 'u1', email: 'admin@procurex.io', roles: ['ADMINISTRATOR'] },
    loading: false,
  }),
}));

vi.mock('../api/notificationApi', () => ({
  notificationApi: {
    getUnreadCount: vi.fn(),
    getNotifications: vi.fn(),
    markAsRead: vi.fn(),
    markAllAsRead: vi.fn(),
  },
}));

vi.mock('../api/requisitionApi', () => ({
  requisitionApi: {
    search: vi.fn(),
  },
}));

vi.mock('../api/organizationApi', () => ({
  organizationApi: {
    listDepartments: vi.fn(),
  },
}));

vi.mock('../api/catalogApi', () => ({
  catalogApi: {
    listCategories: vi.fn(),
    listUnitsOfMeasure: vi.fn(),
    createCategory: vi.fn(),
    createUnitOfMeasure: vi.fn(),
  },
}));

describe('Slice 2 — Responsive, Accessible & State-Complete UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    cleanup();
  });

  it('traps Tab/Shift+Tab focus inside ModalDialog and clamps width for 320px viewports', async () => {
    const onClose = vi.fn();
    const user = userEvent.setup();

    render(
      <ModalDialog isOpen title="Test Modal" onClose={onClose} maxWidth="520px">
        <button type="button">First Control</button>
        <button type="button">Last Control</button>
      </ModalDialog>,
    );

    const dialog = screen.getByRole('dialog');
    expect(dialog.getAttribute('style')).toContain('min(520px, calc(100vw - 1.5rem))');

    const closeBtn = screen.getByRole('button', { name: /Close dialog/i });
    const lastBtn = screen.getByRole('button', { name: 'Last Control' });

    await waitFor(() => expect(document.activeElement).toBe(closeBtn));

    lastBtn.focus();
    await user.tab();
    expect(document.activeElement).toBe(closeBtn);

    await user.tab({ shift: true });
    expect(document.activeElement).toBe(lastBtn);
  });

  it('renders StatusBadge with semantic icon element alongside text label', () => {
    const { container } = render(
      <>
        <StatusBadge status="APPROVED" />
        <StatusBadge status="RETURNED_FOR_CORRECTION" />
        <StatusBadge status="REJECTED" />
      </>,
    );

    expect(container.querySelectorAll('svg[aria-hidden="true"]').length).toBe(3);
    expect(screen.getByText('APPROVED')).toBeDefined();
    expect(screen.getByText('RETURNED FOR CORRECTION')).toBeDefined();
    expect(screen.getByText('REJECTED')).toBeDefined();
  });

  it('provides responsive width and Retry recovery in NotificationDropdown on fetch failure', async () => {
    vi.mocked(notificationApi.getUnreadCount).mockResolvedValue({ unreadCount: 2 });
    vi.mocked(notificationApi.getNotifications)
      .mockRejectedValueOnce(new Error('Network down'))
      .mockResolvedValueOnce({ content: [], totalElements: 0 } as never);

    const user = userEvent.setup();
    render(<NotificationDropdown />);

    await user.click(screen.getByRole('button', { name: /Notifications/i }));

    const region = await screen.findByRole('region', { name: /Procurement Notifications/i });
    expect(region.getAttribute('style')).toContain('calc(100vw - 1rem)');

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('Network down');

    await user.click(screen.getByRole('button', { name: /Retry/i }));
    expect(await screen.findByText(/No notifications yet/i)).toBeDefined();
  });

  it('shows Retry error alert and accessible icon-button labels on RequisitionListView', async () => {
    vi.mocked(organizationApi.listDepartments).mockResolvedValue([]);
    vi.mocked(requisitionApi.search)
      .mockRejectedValueOnce(new Error('Database offline'))
      .mockResolvedValueOnce({ content: [], totalElements: 0 } as never);

    const user = userEvent.setup();
    render(
      <MemoryRouter>
        <RequisitionListView />
      </MemoryRouter>,
    );

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('Database offline');
    expect(screen.getByRole('button', { name: 'Apply filter' })).toBeDefined();
    expect(screen.getByRole('button', { name: 'Reset filter' })).toBeDefined();

    await user.click(screen.getByRole('button', { name: /Retry/i }));
    await waitFor(() => expect(requisitionApi.search).toHaveBeenCalledTimes(2));
  });

  it('uses accessible ModalDialog with labeled inputs and Escape dismiss in CatalogView', async () => {
    vi.mocked(catalogApi.listCategories).mockResolvedValue([]);
    vi.mocked(catalogApi.listUnitsOfMeasure).mockResolvedValue([]);

    const user = userEvent.setup();
    render(
      <MemoryRouter>
        <CatalogView />
      </MemoryRouter>,
    );

    const addBtn = await screen.findByRole('button', { name: /Add spend category/i });
    await user.click(addBtn);

    const dialog = await screen.findByRole('dialog');
    expect(dialog).toBeDefined();
    expect(screen.getByLabelText(/Category code/i)).toBeDefined();
    expect(screen.getByLabelText(/Category name/i)).toBeDefined();

    await user.keyboard('{Escape}');
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('renders accessible 404 NotFoundView with navigation back to workspace', () => {
    render(
      <MemoryRouter>
        <NotFoundView />
      </MemoryRouter>,
    );

    expect(screen.getByText('404 Not Found')).toBeDefined();
    expect(screen.getByRole('heading', { name: /Page Not Found/i })).toBeDefined();
    expect(screen.getByRole('link', { name: /Return to Workspace/i }).getAttribute('href')).toBe('/requisitions');
  });
});
