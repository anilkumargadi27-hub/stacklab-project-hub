import React, { useCallback, useEffect, useState } from 'react';
import { api, formatUtcTimestamp } from '../api/client';
import { RoleBadge } from '../components/StatusBadges';

export default function AnalyticsPage() {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadAnalytics = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.getAnalyticsOverview();
      setData(res);
    } catch (err) {
      setError(err.message || 'Failed to load analytics');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAnalytics();
  }, [loadAnalytics]);

  if (loading && !data) {
    return <div className="card">Loading real-time analytics from PostgreSQL...</div>;
  }

  if (error) {
    return <div className="alert alert-error">{error}</div>;
  }

  const maxStatus = Math.max(1, ...(data.tasksByStatus || []).map((s) => s.count));
  const maxPriority = Math.max(1, ...(data.tasksByPriority || []).map((p) => p.count));

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Analytics &amp; Reporting</h1>
          <p className="page-subtitle">
            Live SQL aggregations • Scope: <strong>{data.scope}</strong> • Generated {formatUtcTimestamp(data.generatedAt)}
          </p>
        </div>
        <button type="button" className="btn btn-secondary" onClick={loadAnalytics}>
          Refresh Metrics
        </button>
      </div>

      <div className="kpi-grid">
        <div className="kpi-card">
          <div className="kpi-label">Total Projects</div>
          <div className="kpi-value">{data.totalProjects}</div>
          <div className="kpi-sub">{data.activeProjects} active · {data.archivedProjects} archived</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Total Tasks</div>
          <div className="kpi-value">{data.totalTasks}</div>
          <div className="kpi-sub">Across authorized projects</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Completed Tasks</div>
          <div className="kpi-value" style={{ color: '#166534' }}>{data.completedTasks}</div>
          <div className="kpi-sub">
            {data.totalTasks > 0
              ? `${((data.completedTasks * 100) / data.totalTasks).toFixed(1)}% overall`
              : '0.0% overall'}
          </div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Pending Tasks</div>
          <div className="kpi-value" style={{ color: '#1e40af' }}>{data.pendingTasks}</div>
          <div className="kpi-sub">All non-completed statuses</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Overdue Tasks</div>
          <div className="kpi-value" style={{ color: '#b91c1c' }}>{data.overdueTasks}</div>
          <div className="kpi-sub">Past UTC deadline &amp; open</div>
        </div>
      </div>

      <div className="grid-2">
        <div className="card">
          <h2>Tasks by Status</h2>
          {data.tasksByStatus.map((item) => (
            <div className="bar-row" key={item.status}>
              <div className="bar-label">
                <span>{item.status}</span>
                <strong>{item.count}</strong>
              </div>
              <div className="bar-track">
                <div
                  className="bar-fill"
                  style={{ width: `${Math.round((item.count / maxStatus) * 100)}%` }}
                />
              </div>
            </div>
          ))}
        </div>

        <div className="card">
          <h2>Tasks by Priority</h2>
          {data.tasksByPriority.map((item) => (
            <div className="bar-row" key={item.priority}>
              <div className="bar-label">
                <span>{item.priority}</span>
                <strong>{item.count}</strong>
              </div>
              <div className="bar-track">
                <div
                  className="bar-fill"
                  style={{
                    width: `${Math.round((item.count / maxPriority) * 100)}%`,
                    background: item.priority === 'Critical' ? '#dc2626' : '#1d4ed8',
                  }}
                />
              </div>
            </div>
          ))}
        </div>
      </div>

      <div className="card">
        <h2>Employee Completion Performance</h2>
        {data.employeePerformance.length === 0 ? (
          <div className="empty-state">No employee records in scope.</div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Role</th>
                  <th>Status</th>
                  <th>Assigned</th>
                  <th>Completed</th>
                  <th>Pending</th>
                  <th>Overdue</th>
                  <th>Completion %</th>
                </tr>
              </thead>
              <tbody>
                {data.employeePerformance.map((emp) => (
                  <tr key={emp.employeeId}>
                    <td>
                      <strong>{emp.fullName}</strong>
                      <div style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>{emp.email}</div>
                    </td>
                    <td><RoleBadge role={emp.role} /></td>
                    <td>
                      <span className={`badge ${emp.active ? 'badge-green' : 'badge-red'}`}>
                        {emp.active ? 'Active' : 'Inactive'}
                      </span>
                    </td>
                    <td>{emp.assignedCount}</td>
                    <td>{emp.completedCount}</td>
                    <td>{emp.pendingCount}</td>
                    <td>{emp.overdueCount}</td>
                    <td style={{ minWidth: '150px' }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                        <div className="bar-track" style={{ flex: 1 }}>
                          <div
                            className="bar-fill"
                            style={{ width: `${emp.completionPercentage}%`, background: '#16a34a' }}
                          />
                        </div>
                        <span className="mono">{emp.completionPercentage.toFixed(1)}%</span>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
