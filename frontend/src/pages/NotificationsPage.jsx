import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, formatUtcTimestamp } from '../api/client';
import { useAuth } from '../context/AuthContext';

export default function NotificationsPage() {
  const { refreshUnreadCount } = useAuth();
  const [inbox, setInbox] = useState(null);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadNotifications = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.listNotifications({
        unreadOnly: unreadOnly ? true : undefined,
        page,
        size: 15,
      });
      setInbox(res);
      await refreshUnreadCount();
    } catch (err) {
      setError(err.message || 'Failed to load notifications');
    } finally {
      setLoading(false);
    }
  }, [unreadOnly, page, refreshUnreadCount]);

  useEffect(() => {
    loadNotifications();
  }, [loadNotifications]);

  const handleMarkRead = async (id) => {
    try {
      await api.markNotificationRead(id);
      await loadNotifications();
    } catch (err) {
      setError(err.message || 'Could not mark notification as read');
    }
  };

  const handleMarkAll = async () => {
    try {
      await api.markAllNotificationsRead();
      await loadNotifications();
    } catch (err) {
      setError(err.message || 'Could not mark notifications as read');
    }
  };

  const items = inbox?.notifications?.items || [];
  const meta = inbox?.notifications;

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Notifications</h1>
          <p className="page-subtitle">
            In-app task assignment notifications scoped strictly to your account.
          </p>
        </div>
        <div className="btn-row">
          <button
            type="button"
            className={`btn btn-sm ${unreadOnly ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => { setUnreadOnly((v) => !v); setPage(0); }}
          >
            {unreadOnly ? 'Showing Unread Only' : 'Show Unread Only'}
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            disabled={!inbox?.unreadCount}
            onClick={handleMarkAll}
          >
            Mark All Read ({inbox?.unreadCount || 0})
          </button>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <div className="card">
        {loading ? (
          <p>Loading notifications...</p>
        ) : items.length === 0 ? (
          <div className="empty-state">No notifications found.</div>
        ) : (
          <>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Status</th>
                    <th>Message</th>
                    <th>Task</th>
                    <th>Created (UTC)</th>
                    <th>Action</th>
                  </tr>
                </thead>
                <tbody>
                  {items.map((n) => (
                    <tr key={n.id} style={{ background: n.read ? 'transparent' : '#eff6ff' }}>
                      <td>
                        <span className={`badge ${n.read ? 'badge-slate' : 'badge-blue'}`}>
                          {n.read ? 'Read' : 'Unread'}
                        </span>
                      </td>
                      <td>
                        <strong>{n.title}</strong>
                        <div>{n.message}</div>
                      </td>
                      <td>
                        {n.taskId ? (
                          <Link to={`/tasks/${n.taskId}`} className="btn btn-secondary btn-sm">
                            Open Task #{n.taskId}
                          </Link>
                        ) : (
                          <span style={{ color: 'var(--muted)' }}>Deleted task</span>
                        )}
                      </td>
                      <td className="mono">{formatUtcTimestamp(n.createdAt)}</td>
                      <td>
                        {!n.read ? (
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            onClick={() => handleMarkRead(n.id)}
                          >
                            Mark Read
                          </button>
                        ) : (
                          <span className="mono">{formatUtcTimestamp(n.readAt)}</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {meta && (
              <div className="pagination-bar">
                <span>Page {meta.page + 1} of {Math.max(meta.totalPages, 1)} ({meta.totalElements} items)</span>
                <div className="btn-row">
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    disabled={!meta.hasPrevious}
                    onClick={() => setPage((p) => p - 1)}
                  >
                    Previous
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    disabled={!meta.hasNext}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    Next
                  </button>
                </div>
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
}
