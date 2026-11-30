import React, { useState, useEffect, useId, useRef } from 'react';
import { Bell, CheckCheck, Clock, AlertTriangle } from 'lucide-react';
import { notificationApi, NotificationItem } from '../../api/notificationApi';

export const NotificationDropdown: React.FC = () => {
  const [unreadCount, setUnreadCount] = useState<number>(0);
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);
  const [isOpen, setIsOpen] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const containerRef = useRef<HTMLDivElement>(null);
  const popoverId = useId();

  useEffect(() => {
    loadUnreadCount();
    const interval = setInterval(loadUnreadCount, 30000);
    return () => clearInterval(interval);
  }, []);

  useEffect(() => {
    if (!isOpen) return;

    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setIsOpen(false);
      }
    };

    const handleClickOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setIsOpen(false);
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    document.addEventListener('mousedown', handleClickOutside);
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      document.removeEventListener('mousedown', handleClickOutside);
    };
  }, [isOpen]);

  const loadUnreadCount = async () => {
    try {
      const res = await notificationApi.getUnreadCount();
      setUnreadCount(res.unreadCount);
    } catch {
      // Background polling failures stay silent to avoid noisy chrome toasts
    }
  };

  const loadNotifications = async () => {
    try {
      setLoading(true);
      setError(null);
      const res = await notificationApi.getNotifications(0, 15);
      setNotifications(res.content);
    } catch (err: any) {
      setError(err?.message || 'Failed to load notifications.');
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
      setError(null);
      await notificationApi.markAsRead(id);
      setNotifications((prev) =>
        prev.map((n) => (n.id === id ? { ...n, isRead: true, readAt: new Date().toISOString() } : n))
      );
      setUnreadCount((prev) => Math.max(0, prev - 1));
    } catch (err: any) {
      setError(err?.message || 'Unable to mark notification as read.');
    }
  };

  const handleMarkAllRead = async () => {
    try {
      setError(null);
      await notificationApi.markAllAsRead();
      setNotifications((prev) =>
        prev.map((n) => ({ ...n, isRead: true, readAt: new Date().toISOString() }))
      );
      setUnreadCount(0);
    } catch (err: any) {
      setError(err?.message || 'Unable to mark all notifications as read.');
    }
  };

  const badgeText = unreadCount > 99 ? '99+' : `${unreadCount}`;
  const buttonAriaLabel =
    unreadCount > 0 ? `Notifications (${badgeText} unread)` : 'Notifications';

  return (
    <div ref={containerRef} className="dropdown position-relative">
      <button
        type="button"
        className="btn-px btn-px-sm btn-px-secondary position-relative d-flex align-items-center justify-content-center p-2"
        onClick={handleToggle}
        aria-label={buttonAriaLabel}
        aria-expanded={isOpen}
        aria-controls={popoverId}
        style={{ minWidth: '34px', height: '34px' }}
      >
        <Bell size={16} className="text-secondary" />
      </button>
      {unreadCount > 0 && (
        <span
          aria-hidden="true"
          className="position-absolute top-0 start-100 translate-middle badge rounded-pill bg-danger tabular-nums"
          style={{ fontSize: '0.65rem', pointerEvents: 'none', zIndex: 2 }}
        >
          {badgeText}
        </span>
      )}

      {isOpen && (
        <div
          id={popoverId}
          role="region"
          aria-label="Procurement Notifications"
          className="dropdown-menu dropdown-menu-end shadow p-0 show surface-card"
          style={{
            width: '340px',
            maxWidth: 'calc(100vw - 1rem)',
            maxHeight: '420px',
            overflowY: 'auto',
            right: 0,
          }}
        >
          <div
            className="p-3 border-bottom d-flex align-items-center justify-content-between"
            style={{ background: 'var(--px-surface-subtle, #F5F2EB)' }}
          >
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

          {error && (
            <div className="alert-px alert-px-danger m-2 py-2 px-3 small d-flex align-items-center justify-content-between gap-2" role="alert">
              <div className="d-flex align-items-center gap-2">
                <AlertTriangle size={14} className="flex-shrink-0" aria-hidden="true" />
                <span>{error}</span>
              </div>
              <button
                type="button"
                className="btn-px btn-px-ghost btn-px-sm flex-shrink-0"
                onClick={loadNotifications}
                disabled={loading}
              >
                Retry
              </button>
            </div>
          )}

          <div className="list-group list-group-flush">
            {loading ? (
              <div className="p-4 text-center text-muted small">Loading notifications...</div>
            ) : notifications.length === 0 ? (
              <div className="p-4 text-center text-muted small">No notifications yet.</div>
            ) : (
              notifications.map((n) => (
                <div
                  key={n.id}
                  className={`list-group-item list-group-item-action p-3 ${!n.isRead ? 'bg-light-subtle' : ''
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
                        aria-label={`Mark notification "${n.title}" as read`}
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
                  <div className="d-flex align-items-center justify-content-between gap-2 text-muted tabular-nums" style={{ fontSize: '0.72rem' }}>
                    <span className="d-flex align-items-center gap-1">
                      <Clock size={12} />
                      <span>{new Date(n.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</span>
                    </span>
                    {n.link && n.link !== '/' && (
                      <a
                        href={n.link}
                        className="text-primary text-decoration-none fw-semibold"
                        onClick={() => setIsOpen(false)}
                      >
                        Open →
                      </a>
                    )}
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
