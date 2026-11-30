import { apiFetch } from './client';

export interface NotificationItem {
  id: string;
  orgId: string;
  userId: string;
  title: string;
  message: string;
  eventType: string;
  referenceType?: string;
  referenceId?: string;
  link?: string;
  isRead: boolean;
  readAt?: string;
  createdAt: string;
}

export interface UnreadCountResponse {
  unreadCount: number;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export const notificationApi = {
  getNotifications: async (page = 0, size = 15): Promise<PageResponse<NotificationItem>> => {
    return apiFetch<PageResponse<NotificationItem>>(`/api/v1/notifications?page=${page}&size=${size}`);
  },

  getUnreadCount: async (): Promise<UnreadCountResponse> => {
    return apiFetch<UnreadCountResponse>('/api/v1/notifications/unread-count');
  },

  markAsRead: async (id: string): Promise<NotificationItem> => {
    return apiFetch<NotificationItem>(`/api/v1/notifications/${id}/read`, {
      method: 'POST',
    });
  },

  markAllAsRead: async (): Promise<{ markedReadCount: number }> => {
    return apiFetch<{ markedReadCount: number }>('/api/v1/notifications/mark-all-read', {
      method: 'POST',
    });
  },

  processOutbox: async (batchSize = 50): Promise<{ processedCount: number; successCount: number; failureCount: number }> => {
    return apiFetch<{ processedCount: number; successCount: number; failureCount: number }>(
      `/api/v1/notifications/outbox/process?batchSize=${batchSize}`,
      { method: 'POST' }
    );
  },
};
