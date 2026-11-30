import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, formatUtcTimestamp } from '../api/client';
import { useAuth } from '../context/AuthContext';

export default function ActivityPage() {
  const { user } = useAuth();
  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';

  const [activityPage, setActivityPage] = useState(null);
  const [filters, setFilters] = useState({ projectId: '', taskId: '', action: '', page: 0, size: 20 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadActivity = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.listActivity(filters);
      setActivityPage(res);
    } catch (err) {
      setError(err.message || 'Failed to load activity log');
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    loadActivity();
  }, [loadActivity]);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Activity History</h1>
          <p className="page-subtitle">
            {user?.role === 'ADMIN'
              ? 'Organization-wide audit trail across users, projects, and tasks (including deleted tasks).'
              : user?.role === 'MANAGER'
              ? 'Audit trail scoped to projects you own.'
              : 'Audit trail for tasks currently assigned to you.'}
          </p>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <div className="card">
        <div className="filters-bar">
          {isManagerOrAdmin && (
            <div>
              <label htmlFor="act-proj">Project ID</label>
              <input
                id="act-proj"
                type="number"
                min="1"
                value={filters.projectId}
                onChange={(e) => setFilters({ ...filters, projectId: e.target.value, page: 0 })}
                placeholder="Any"
              />
            </div>
          )}
          <div>
            <label htmlFor="act-task">Task ID</label>
            <input
              id="act-task"
              type="number"
              min="1"
              value={filters.taskId}
              onChange={(e) => setFilters({ ...filters, taskId: e.target.value, page: 0 })}
              placeholder="Any"
            />
          </div>
          <div>
            <label htmlFor="act-action">Action</label>
            <select
              id="act-action"
              value={filters.action}
              onChange={(e) => setFilters({ ...filters, action: e.target.value, page: 0 })}
            >
              <option value="">All Actions</option>
              <option value="TASK_CREATED">TASK_CREATED</option>
              <option value="TASK_ASSIGNED">TASK_ASSIGNED</option>
              <option value="TASK_REASSIGNED">TASK_REASSIGNED</option>
              <option value="TASK_UPDATED">TASK_UPDATED</option>
              <option value="TASK_STATUS_CHANGED">TASK_STATUS_CHANGED</option>
              <option value="TASK_COMPLETED">TASK_COMPLETED</option>
              <option value="TASK_REOPENED">TASK_REOPENED</option>
              <option value="TASK_DELETED">TASK_DELETED</option>
              <option value="PROJECT_CREATED">PROJECT_CREATED</option>
              <option value="PROJECT_ARCHIVED">PROJECT_ARCHIVED</option>
              <option value="USER_CREATED">USER_CREATED</option>
              <option value="USER_DEACTIVATED">USER_DEACTIVATED</option>
            </select>
          </div>
        </div>
      </div>

      <div className="card">
        {loading ? (
          <p>Loading activity...</p>
        ) : !activityPage || activityPage.items.length === 0 ? (
          <div className="empty-state">No activity records match the filters.</div>
        ) : (
          <>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Timestamp (UTC)</th>
                    <th>Actor</th>
                    <th>Action</th>
                    <th>Summary</th>
                    <th>Reference</th>
                  </tr>
                </thead>
                <tbody>
                  {activityPage.items.map((item) => (
                    <tr key={item.id}>
                      <td className="mono">{formatUtcTimestamp(item.createdAt)}</td>
                      <td>{item.actorName}</td>
                      <td><span className="badge badge-slate">{item.action}</span></td>
                      <td>
                        <div>{item.summary}</div>
                        {item.details && <div className="mono" style={{ color: 'var(--muted)' }}>{item.details}</div>}
                      </td>
                      <td>
                        {item.taskId && item.action !== 'TASK_DELETED' ? (
                          <Link to={`/tasks/${item.taskId}`}>Task #{item.taskId}</Link>
                        ) : item.taskId ? (
                          <span className="mono">Task #{item.taskId} (deleted)</span>
                        ) : item.projectId ? (
                          <span className="mono">Project #{item.projectId}</span>
                        ) : (
                          <span className="mono">{item.entityType} #{item.entityId}</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="pagination-bar">
              <span>Page {activityPage.page + 1} of {Math.max(activityPage.totalPages, 1)} ({activityPage.totalElements} entries)</span>
              <div className="btn-row">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!activityPage.hasPrevious}
                  onClick={() => setFilters((prev) => ({ ...prev, page: prev.page - 1 }))}
                >
                  Previous
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!activityPage.hasNext}
                  onClick={() => setFilters((prev) => ({ ...prev, page: prev.page + 1 }))}
                >
                  Next
                </button>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
