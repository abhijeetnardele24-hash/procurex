import React, { useState, useEffect } from 'react';
import { Bell, CheckCheck, Clock } from 'lucide-react';
import { notificationApi, NotificationItem } from '../../api/notificationApi';

export const NotificationDropdown: React.FC = () => {
  const [unreadCount, setUnreadCount] = useState<number>(0);
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);
  const [isOpen, setIsOpen] = useState(false);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    loadUnreadCount();
    const interval = setInterval(loadUnreadCount, 30000);
    return () => clearInterval(interval);
  }, []);

  const loadUnreadCount = async () => {
    try {
      const res = await notificationApi.getUnreadCount();
      setUnreadCount(res.unreadCount);
    } catch {
      // Ignore background poll errors
    }
  };

  const loadNotifications = async () => {
    try {
      setLoading(true);
      const res = await notificationApi.getNotifications(0, 15);
      setNotifications(res.content);
    } catch {
      // Ignore
    } finally {
      setLoading(false);
    }
  };

  const handleToggle = () => {
    const nextState = !isOpen;
    setIsOpen(nextState);
    if (nextState) {
      loadNotifications();
    }
  };

  const handleMarkRead = async (id: string, e: React.MouseEvent) => {
    e.stopPropagation();
    try {
      await notificationApi.markAsRead(id);
      setNotifications((prev) =>
        prev.map((n) => (n.id === id ? { ...n, isRead: true, readAt: new Date().toISOString() } : n))
      );
      setUnreadCount((prev) => Math.max(0, prev - 1));
    } catch {
      // Ignore
    }
  };

  const handleMarkAllRead = async () => {
    try {
      await notificationApi.markAllAsRead();
      setNotifications((prev) =>
        prev.map((n) => ({ ...n, isRead: true, readAt: new Date().toISOString() }))
      );
      setUnreadCount(0);
    } catch {
      // Ignore
    }
  };

  return (
    <div className="dropdown position-relative">
      <button
        type="button"
        className="btn btn-sm border position-relative d-flex align-items-center justify-content-center p-2 text-dark"
        onClick={handleToggle}
        aria-label="Notifications"
        style={{
          background: 'var(--px-surface-content, #FBFAF7)',
          borderColor: 'var(--px-border, rgba(51,55,49,0.14))',
        }}
      >
        <Bell size={16} className="text-secondary" />
        {unreadCount > 0 && (
          <span
            className="position-absolute top-0 start-100 translate-middle badge rounded-pill bg-danger"
            style={{ fontSize: '0.65rem' }}
          >
            {unreadCount > 99 ? '99+' : unreadCount}
            <span className="visually-hidden">unread notifications</span>
          </span>
        )}
      </button>

      {isOpen && (
        <div
          className="dropdown-menu dropdown-menu-end shadow p-0 show"
          style={{ width: '340px', maxHeight: '420px', overflowY: 'auto', right: 0 }}
        >
          <div className="p-3 border-bottom d-flex align-items-center justify-content-between bg-light">
            <h6 className="mb-0 fw-bold" style={{ fontSize: '0.9rem' }}>
              Procurement Notifications
            </h6>
            {unreadCount > 0 && (
              <button
                type="button"
                className="btn btn-link btn-sm text-decoration-none p-0 d-flex align-items-center gap-1"
                style={{ fontSize: '0.78rem' }}
                onClick={handleMarkAllRead}
              >
                <CheckCheck size={14} /> Mark all read
              </button>
            )}
          </div>

          <div className="list-group list-group-flush">
            {loading ? (
              <div className="p-4 text-center text-muted small">Loading notifications...</div>
            ) : notifications.length === 0 ? (
              <div className="p-4 text-center text-muted small">No notifications yet.</div>
            ) : (
              notifications.map((n) => (
                <div
                  key={n.id}
                  className={`list-group-item list-group-item-action p-3 ${
                    !n.isRead ? 'bg-light-subtle' : ''
                  }`}
                  style={{ borderLeft: !n.isRead ? '3px solid var(--px-pine-primary, #195C4A)' : undefined }}
                >
                  <div className="d-flex justify-content-between align-items-start mb-1">
                    <span
                      className={`small fw-semibold ${!n.isRead ? 'text-dark' : 'text-secondary'}`}
                    >
                      {n.title}
                    </span>
                    {!n.isRead && (
                      <button
                        type="button"
                        className="btn btn-link text-muted p-0 ms-2"
                        title="Mark as read"
                        onClick={(e) => handleMarkRead(n.id, e)}
                      >
                        <CheckCheck size={14} />
                      </button>
                    )}
                  </div>
                  <p className="small text-muted mb-1" style={{ fontSize: '0.8rem' }}>
                    {n.message}
                  </p>
                  <div className="d-flex align-items-center gap-1 text-muted" style={{ fontSize: '0.72rem' }}>
                    <Clock size={12} />
                    <span>{new Date(n.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</span>
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      )}
    </div>
  );
};
