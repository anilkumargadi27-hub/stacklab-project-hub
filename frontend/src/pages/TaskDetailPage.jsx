import React, { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  api,
  formatUtcTimestamp,
  fromDatetimeLocalToIso,
  toDatetimeLocalValue,
} from '../api/client';
import { OverdueBadge, PriorityBadge, StatusBadge } from '../components/StatusBadges';
import { useAuth } from '../context/AuthContext';

const STATUS_OPTIONS = ['To Do', 'In Progress', 'Review', 'Completed'];
const PRIORITY_OPTIONS = ['Low', 'Medium', 'High', 'Critical'];

export default function TaskDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const canManage = user?.role === 'ADMIN' || user?.role === 'MANAGER';

  const [task, setTask] = useState(null);
  const [activity, setActivity] = useState([]);
  const [projects, setProjects] = useState([]);
  const [assignees, setAssignees] = useState([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  // Preserve the exact last-read version in editor state so stale concurrent tab edits trigger 409 Conflict.
  const [loadedVersion, setLoadedVersion] = useState(null);
  const [form, setForm] = useState({
    title: '',
    description: '',
    projectId: '',
    assigneeId: '',
    deadlineLocal: '',
    priority: 'Medium',
    status: 'To Do',
  });

  const [error, setError] = useState('');
  const [conflictInfo, setConflictInfo] = useState(null);
  const [successMsg, setSuccessMsg] = useState('');
  const [confirmDelete, setConfirmDelete] = useState(false);

  const loadTaskAndHistory = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [taskData, actData] = await Promise.all([
        api.getTask(id),
        api.getTaskActivity(id, { page: 0, size: 50 }),
      ]);
      setTask(taskData);
      setLoadedVersion(taskData.version);
      setForm({
        title: taskData.title,
        description: taskData.description || '',
        projectId: String(taskData.projectId),
        assigneeId: String(taskData.assigneeId),
        deadlineLocal: toDatetimeLocalValue(taskData.deadline),
        priority: taskData.priority,
        status: taskData.status,
      });
      setActivity(actData.items || []);
      setConflictInfo(null);
    } catch (err) {
      setError(err.message || 'Failed to load task');
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    loadTaskAndHistory();
  }, [loadTaskAndHistory]);

  useEffect(() => {
    if (!canManage) return;
    Promise.all([api.listProjects({ size: 100 }), api.listAssignees()])
      .then(([projRes, assignRes]) => {
        setProjects(projRes.items || []);
        setAssignees(assignRes || []);
      })
      .catch(() => {});
  }, [canManage]);

  const handleSave = async (e) => {
    e.preventDefault();
    setError('');
    setSuccessMsg('');
    setConflictInfo(null);
    setSaving(true);

    try {
      const payload = canManage
        ? {
            version: loadedVersion,
            title: form.title,
            description: form.description,
            projectId: Number(form.projectId),
            assigneeId: Number(form.assigneeId),
            deadline: fromDatetimeLocalToIso(form.deadlineLocal),
            priority: form.priority,
            status: form.status,
          }
        : {
            version: loadedVersion,
            status: form.status,
          };

      const updated = await api.updateTask(id, payload);
      setTask(updated);
      setLoadedVersion(updated.version);
      setForm({
        title: updated.title,
        description: updated.description || '',
        projectId: String(updated.projectId),
        assigneeId: String(updated.assigneeId),
        deadlineLocal: toDatetimeLocalValue(updated.deadline),
        priority: updated.priority,
        status: updated.status,
      });
      const actData = await api.getTaskActivity(id, { page: 0, size: 50 });
      setActivity(actData.items || []);
      setSuccessMsg(`Saved changes cleanly. Task is now at version v${updated.version}.`);
    } catch (err) {
      if (err.status === 409 && err.code === 'OPTIMISTIC_LOCK_CONFLICT') {
        setConflictInfo({
          message: err.message,
          expectedVersion: loadedVersion,
          currentVersion: err.currentVersion,
        });
      } else {
        setError(err.message || 'Failed to save task');
      }
    } finally {
      setSaving(false);
    }
  };

  const handleReloadLatest = async () => {
    setSuccessMsg('');
    await loadTaskAndHistory();
    setSuccessMsg('Reloaded latest version from server.');
  };

  const handleDelete = async () => {
    setError('');
    setConflictInfo(null);
    try {
      await api.deleteTask(id, loadedVersion);
      navigate('/tasks');
    } catch (err) {
      if (err.status === 409 && err.code === 'OPTIMISTIC_LOCK_CONFLICT') {
        setConflictInfo({
          message: err.message,
          expectedVersion: loadedVersion,
          currentVersion: err.currentVersion,
        });
      } else {
        setError(err.message || 'Failed to delete task');
      }
      setConfirmDelete(false);
    }
  };

  if (loading && !task) {
    return <div className="card">Loading task details...</div>;
  }

  if (!task) {
    return (
      <div className="card">
        <div className="alert alert-error">{error || 'Task not found'}</div>
        <Link to="/tasks" className="btn btn-secondary">Back to Tasks</Link>
      </div>
    );
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <div className="btn-row" style={{ marginBottom: '0.35rem' }}>
            <Link to="/tasks" className="btn btn-secondary btn-sm">&larr; Back to Tasks</Link>
            <span className="badge badge-purple">Loaded Version: v{loadedVersion}</span>
            <StatusBadge status={task.status} />
            <PriorityBadge priority={task.priority} />
            <OverdueBadge overdue={task.overdue} />
            {task.projectArchived && <span className="badge badge-slate">Archived Project (Read-Only)</span>}
          </div>
          <h1>Task #{task.id}: {task.title}</h1>
        </div>
      </div>

      {conflictInfo && (
        <div className="alert alert-warn" role="alert">
          <div style={{ fontWeight: 700, marginBottom: '0.3rem' }}>
            Concurrent Edit Conflict (HTTP 409)
          </div>
          <div>{conflictInfo.message}</div>
          <div style={{ marginTop: '0.45rem', fontSize: '0.84rem' }}>
            Your editor held <strong>v{conflictInfo.expectedVersion}</strong>
            {conflictInfo.currentVersion != null && (
              <> while the database is now at <strong>v{conflictInfo.currentVersion}</strong></>
            )}. Your unsaved draft is preserved below so you can review after reloading.
          </div>
          <div style={{ marginTop: '0.7rem' }}>
            <button type="button" className="btn btn-primary btn-sm" onClick={handleReloadLatest}>
              Reload Latest Task
            </button>
          </div>
        </div>
      )}

      {error && <div className="alert alert-error">{error}</div>}
      {successMsg && <div className="alert alert-success">{successMsg}</div>}

      <div className="grid-2">
        <div className="card">
          <h2>{canManage ? 'Edit Task (Optimistic Locking)' : 'Update Progress Status'}</h2>
          <form onSubmit={handleSave}>
            {canManage ? (
              <>
                <div className="field">
                  <label htmlFor="ed-title">Title</label>
                  <input
                    id="ed-title"
                    required
                    disabled={task.projectArchived}
                    value={form.title}
                    onChange={(e) => setForm({ ...form, title: e.target.value })}
                  />
                </div>
                <div className="field">
                  <label htmlFor="ed-desc">Description</label>
                  <textarea
                    id="ed-desc"
                    disabled={task.projectArchived}
                    value={form.description}
                    onChange={(e) => setForm({ ...form, description: e.target.value })}
                  />
                </div>
                <div className="form-grid">
                  <div className="field">
                    <label htmlFor="ed-project">Project</label>
                    <select
                      id="ed-project"
                      disabled={task.projectArchived}
                      value={form.projectId}
                      onChange={(e) => setForm({ ...form, projectId: e.target.value })}
                    >
                      {projects.map((p) => (
                        <option key={p.id} value={p.id}>{p.name}{p.archived ? ' (Archived)' : ''}</option>
                      ))}
                    </select>
                  </div>
                  <div className="field">
                    <label htmlFor="ed-assignee">Assignee</label>
                    <select
                      id="ed-assignee"
                      disabled={task.projectArchived}
                      value={form.assigneeId}
                      onChange={(e) => setForm({ ...form, assigneeId: e.target.value })}
                    >
                      {assignees.map((a) => (
                        <option key={a.id} value={a.id}>{a.fullName} ({a.role})</option>
                      ))}
                    </select>
                  </div>
                  <div className="field">
                    <label htmlFor="ed-deadline">Deadline</label>
                    <input
                      id="ed-deadline"
                      type="datetime-local"
                      required
                      disabled={task.projectArchived}
                      value={form.deadlineLocal}
                      onChange={(e) => setForm({ ...form, deadlineLocal: e.target.value })}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="ed-priority">Priority</label>
                    <select
                      id="ed-priority"
                      disabled={task.projectArchived}
                      value={form.priority}
                      onChange={(e) => setForm({ ...form, priority: e.target.value })}
                    >
                      {PRIORITY_OPTIONS.map((p) => (
                        <option key={p} value={p}>{p}</option>
                      ))}
                    </select>
                  </div>
                </div>
              </>
            ) : (
              <div className="alert alert-warn" style={{ fontSize: '0.84rem' }}>
                As an Employee, only task <strong>Status</strong> may be updated. Assignee, project, deadline, and priority are read-only and enforced by the backend.
              </div>
            )}

            <div className="field">
              <label htmlFor="ed-status">Status</label>
              <select
                id="ed-status"
                disabled={task.projectArchived}
                value={form.status}
                onChange={(e) => setForm({ ...form, status: e.target.value })}
              >
                {STATUS_OPTIONS.map((s) => (
                  <option key={s} value={s}>{s}</option>
                ))}
              </select>
            </div>

            <div className="btn-row">
              <button
                type="submit"
                className="btn btn-primary"
                disabled={saving || task.projectArchived}
              >
                {saving ? 'Saving...' : `Save Changes (v${loadedVersion})`}
              </button>

              {canManage && !task.projectArchived && !confirmDelete && (
                <button
                  type="button"
                  className="btn btn-danger"
                  onClick={() => setConfirmDelete(true)}
                >
                  Delete Task
                </button>
              )}

              {canManage && confirmDelete && (
                <>
                  <button type="button" className="btn btn-danger" onClick={handleDelete}>
                    Confirm Delete (v{loadedVersion})
                  </button>
                  <button type="button" className="btn btn-secondary" onClick={() => setConfirmDelete(false)}>
                    Cancel
                  </button>
                </>
              )}
            </div>
          </form>
        </div>

        <div className="card">
          <h2>Metadata &amp; Timestamps</h2>
          <table>
            <tbody>
              <tr><th>Project</th><td>{task.projectName}</td></tr>
              <tr><th>Assignee</th><td>{task.assigneeName} ({task.assigneeEmail})</td></tr>
              <tr><th>Deadline</th><td className="mono">{formatUtcTimestamp(task.deadline)}</td></tr>
              <tr><th>Overdue</th><td>{task.overdue ? 'Yes (Past deadline & not Completed)' : 'No'}</td></tr>
              <tr><th>Current Version</th><td className="mono">v{task.version}</td></tr>
              <tr><th>Created At</th><td className="mono">{formatUtcTimestamp(task.createdAt)}</td></tr>
              <tr><th>Updated At</th><td className="mono">{formatUtcTimestamp(task.updatedAt)}</td></tr>
              <tr>
                <th>Completed At</th>
                <td className="mono">{task.completedAt ? formatUtcTimestamp(task.completedAt) : 'Not completed'}</td>
              </tr>
            </tbody>
          </table>
          {!canManage && task.description && (
            <div style={{ marginTop: '1rem' }}>
              <strong>Description</strong>
              <p style={{ marginTop: '0.35rem', whiteSpace: 'pre-wrap' }}>{task.description}</p>
            </div>
          )}
        </div>
      </div>

      <div className="card">
        <h2>Task Activity History</h2>
        {activity.length === 0 ? (
          <div className="empty-state">No activity recorded yet.</div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Time (UTC)</th>
                  <th>Actor</th>
                  <th>Action</th>
                  <th>Summary</th>
                  <th>Details</th>
                </tr>
              </thead>
              <tbody>
                {activity.map((item) => (
                  <tr key={item.id}>
                    <td className="mono">{formatUtcTimestamp(item.createdAt)}</td>
                    <td>{item.actorName}</td>
                    <td><span className="badge badge-slate">{item.action}</span></td>
                    <td>{item.summary}</td>
                    <td className="mono">{item.details || '—'}</td>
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
