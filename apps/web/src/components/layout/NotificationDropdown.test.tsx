import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { notificationApi } from '../../api/notificationApi';
import { NotificationDropdown } from './NotificationDropdown';

vi.mock('../../api/notificationApi', () => ({
  notificationApi: {
    getUnreadCount: vi.fn(),
    getNotifications: vi.fn(),
    markAsRead: vi.fn(),
    markAllAsRead: vi.fn(),
  },
}));

describe('NotificationDropdown Accessibility & Error Handling', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(notificationApi.getUnreadCount).mockResolvedValue({ unreadCount: 1 });
  });

  it('toggles aria-expanded, closes on Escape, and surfaces API errors', async () => {
    vi.mocked(notificationApi.getNotifications).mockRejectedValueOnce(new Error('Service timeout'));

    render(<NotificationDropdown />);

    const bellButton = screen.getByRole('button', { name: /Notifications/i });
    expect(bellButton.getAttribute('aria-expanded')).toBe('false');

    fireEvent.click(bellButton);

    expect(bellButton.getAttribute('aria-expanded')).toBe('true');
    const region = await screen.findByRole('region', { name: 'Procurement Notifications' });
    expect(region).toBeDefined();
    expect(await screen.findByText('Service timeout')).toBeDefined();

    fireEvent.keyDown(window, { key: 'Escape' });

    await waitFor(() => {
      expect(bellButton.getAttribute('aria-expanded')).toBe('false');
      expect(screen.queryByRole('region', { name: 'Procurement Notifications' })).toBeNull();
    });
  });
});
