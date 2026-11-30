import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, formatUtcTimestamp, fromDatetimeLocalToIso } from '../api/client';
import { OverdueBadge, PriorityBadge, StatusBadge } from '../components/StatusBadges';
import { useAuth } from '../context/AuthContext';

const STATUS_OPTIONS = ['To Do', 'In Progress', 'Review', 'Completed'];
const PRIORITY_OPTIONS = ['Low', 'Medium', 'High', 'Critical'];

export default function TasksPage() {
  const { user } = useAuth();
  const canManage = user?.role === 'ADMIN' || user?.role === 'MANAGER';

  const [tasksPage, setTasksPage] = useState(null);
  const [projects, setProjects] = useState([]);
  const [assignees, setAssignees] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [filters, setFilters] = useState({
    projectId: '',
    assigneeId: '',
    status: '',
    priority: '',
    overdue: '',
    search: '',
    sortBy: 'deadline',
    sortDir: 'asc',
    page: 0,
    size: 10,
  });

  const [showCreate, setShowCreate] = useState(false);
  const [createForm, setCreateForm] = useState({
    title: '',
    description: '',
    projectId: '',
    assigneeId: '',
    deadlineLocal: '',
    priority: 'High',
    status: 'To Do',
  });
  const [creating, setCreating] = useState(false);

  const loadTasks = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.listTasks(filters);
      setTasksPage(res);
    } catch (err) {
      setError(err.message || 'Failed to load tasks');
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    loadTasks();
  }, [loadTasks]);

  useEffect(() => {
    if (!canManage) return;
    Promise.all([
      api.listProjects({ size: 100 }),
      api.listAssignees(),
    ])
      .then(([projRes, assigneesRes]) => {
        const all = projRes.items || [];
        const activeOnly = all.filter((p) => !p.archived);
        setProjects(all);
        setAssignees(assigneesRes || []);
        setCreateForm((prev) => ({
          ...prev,
          projectId: prev.projectId || String(activeOnly[0]?.id || ''),
          assigneeId: prev.assigneeId || String(assigneesRes?.[0]?.id || ''),
        }));
      })
      .catch(() => {});
  }, [canManage]);

  const updateFilter = (key, value) => {
    setFilters((prev) => ({ ...prev, [key]: value, page: 0 }));
  };

  const handleCreateTask = async (e) => {
    e.preventDefault();
    setError('');
    setBanner('');
    const deadlineIso = fromDatetimeLocalToIso(createForm.deadlineLocal);
    if (!deadlineIso) {
      setError('Please select a valid deadline date and time.');
      return;
    }
    setCreating(true);
    try {
      const created = await api.createTask({
        title: createForm.title,
        description: createForm.description || null,
        projectId: Number(createForm.projectId),
        assigneeId: Number(createForm.assigneeId),
        deadline: deadlineIso,
        priority: createForm.priority,
        status: createForm.status,
      });
      setBanner(`Created task #${created.id} '${created.title}' and notified ${created.assigneeName}.`);
      setCreateForm((prev) => ({ ...prev, title: '', description: '' }));
      setShowCreate(false);
      await loadTasks();
    } catch (err) {
      setError(err.message || 'Could not create task');
    } finally {
      setCreating(false);
    }
  };

  const handleQuickStatusChange = async (task, newStatus) => {
    if (newStatus === task.status) return;
    setError('');
    setBanner('');
    try {
      const updated = await api.updateTask(task.id, {
        version: task.version,
        status: newStatus,
      });
      setBanner(`Task #${updated.id} moved to '${updated.status}' (v${updated.version}).`);
      await loadTasks();
    } catch (err) {
      setError(err.message || 'Could not update task status');
      if (err.status === 409) {
        await loadTasks();
      }
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>{canManage ? 'Tasks' : 'My Tasks'}</h1>
          <p className="page-subtitle">
            {canManage
              ? 'Create, assign, filter, and track tasks across your authorized projects.'
              : 'View your assigned tasks and update work progress status.'}
          </p>
        </div>
        {canManage && (
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => setShowCreate((v) => !v)}
          >
            {showCreate ? 'Close New Task' : '+ New Task'}
          </button>
        )}
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {banner && <div className="alert alert-success">{banner}</div>}

      {canManage && showCreate && (
        <div className="card">
          <h2>Create &amp; Assign Task</h2>
          {projects.filter((p) => !p.archived).length === 0 ? (
            <div className="alert alert-warn">
              No active (non-archived) projects found. <Link to="/projects">Create a project first</Link>.
            </div>
          ) : (
            <form onSubmit={handleCreateTask}>
              <div className="form-grid">
                <div className="field">
                  <label htmlFor="task-title">Title</label>
                  <input
                    id="task-title"
                    required
                    minLength={2}
                    value={createForm.title}
                    onChange={(e) => setCreateForm({ ...createForm, title: e.target.value })}
                    placeholder="Verify release checklist"
                  />
                </div>
                <div className="field">
                  <label htmlFor="task-project">Project</label>
                  <select
                    id="task-project"
                    required
                    value={createForm.projectId}
                    onChange={(e) => setCreateForm({ ...createForm, projectId: e.target.value })}
                  >
                    {projects.filter((p) => !p.archived).map((p) => (
                      <option key={p.id} value={p.id}>
                        {p.name}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="field">
                  <label htmlFor="task-assignee">Assignee</label>
                  <select
                    id="task-assignee"
                    required
                    value={createForm.assigneeId}
                    onChange={(e) => setCreateForm({ ...createForm, assigneeId: e.target.value })}
                  >
                    {assignees.map((a) => (
                      <option key={a.id} value={a.id}>
                        {a.fullName} ({a.role})
                      </option>
                    ))}
                  </select>
                </div>
                <div className="field">
                  <label htmlFor="task-deadline">Deadline (local time, stored in UTC)</label>
                  <input
                    id="task-deadline"
                    type="datetime-local"
                    required
                    value={createForm.deadlineLocal}
                    onChange={(e) => setCreateForm({ ...createForm, deadlineLocal: e.target.value })}
                  />
                </div>
                <div className="field">
                  <label htmlFor="task-priority">Priority</label>
                  <select
                    id="task-priority"
                    value={createForm.priority}
                    onChange={(e) => setCreateForm({ ...createForm, priority: e.target.value })}
                  >
                    {PRIORITY_OPTIONS.map((p) => (
                      <option key={p} value={p}>{p}</option>
                    ))}
                  </select>
                </div>
                <div className="field">
                  <label htmlFor="task-status">Initial Status</label>
                  <select
                    id="task-status"
                    value={createForm.status}
                    onChange={(e) => setCreateForm({ ...createForm, status: e.target.value })}
                  >
                    {STATUS_OPTIONS.map((s) => (
                      <option key={s} value={s}>{s}</option>
                    ))}
                  </select>
                </div>
              </div>
              <div className="field">
                <label htmlFor="task-desc">Description</label>
                <textarea
                  id="task-desc"
                  value={createForm.description}
                  onChange={(e) => setCreateForm({ ...createForm, description: e.target.value })}
                  placeholder="Optional task details and acceptance criteria..."
                />
              </div>
              <button type="submit" className="btn btn-primary" disabled={creating}>
                {creating ? 'Creating...' : 'Create Task'}
              </button>
            </form>
          )}
        </div>
      )}

      <div className="card">
        <div className="filters-bar">
          {canManage && (
            <div>
              <label htmlFor="f-project">Project</label>
              <select
                id="f-project"
                value={filters.projectId}
                onChange={(e) => updateFilter('projectId', e.target.value)}
              >
                <option value="">All Projects</option>
                {projects.map((p) => (
                  <option key={p.id} value={p.id}>{p.name}</option>
                ))}
              </select>
            </div>
          )}
          {canManage && (
            <div>
              <label htmlFor="f-assignee">Assignee</label>
              <select
                id="f-assignee"
                value={filters.assigneeId}
                onChange={(e) => updateFilter('assigneeId', e.target.value)}
              >
                <option value="">All Assignees</option>
                {assignees.map((a) => (
                  <option key={a.id} value={a.id}>{a.fullName}</option>
                ))}
              </select>
            </div>
          )}
          <div>
            <label htmlFor="f-status">Status</label>
            <select
              id="f-status"
              value={filters.status}
              onChange={(e) => updateFilter('status', e.target.value)}
            >
              <option value="">All Statuses</option>
              {STATUS_OPTIONS.map((s) => (
                <option key={s} value={s}>{s}</option>
              ))}
            </select>
          </div>
          <div>
            <label htmlFor="f-priority">Priority</label>
            <select
              id="f-priority"
              value={filters.priority}
              onChange={(e) => updateFilter('priority', e.target.value)}
            >
              <option value="">All Priorities</option>
              {PRIORITY_OPTIONS.map((p) => (
                <option key={p} value={p}>{p}</option>
              ))}
            </select>
          </div>
          <div>
            <label htmlFor="f-overdue">Overdue</label>
            <select
              id="f-overdue"
              value={filters.overdue}
              onChange={(e) => updateFilter('overdue', e.target.value)}
            >
              <option value="">All</option>
              <option value="true">Overdue Only</option>
              <option value="false">On Track / Completed</option>
            </select>
          </div>
          <div>
            <label htmlFor="f-sort">Sort By</label>
            <select
              id="f-sort"
              value={`${filters.sortBy}:${filters.sortDir}`}
              onChange={(e) => {
                const [sortBy, sortDir] = e.target.value.split(':');
                setFilters((prev) => ({ ...prev, sortBy, sortDir, page: 0 }));
              }}
            >
              <option value="deadline:asc">Deadline (Earliest)</option>
              <option value="deadline:desc">Deadline (Latest)</option>
              <option value="id:desc">Newest Created</option>
              <option value="priority:asc">Priority</option>
              <option value="status:asc">Status</option>
            </select>
          </div>
          <div>
            <label htmlFor="f-search">Search</label>
            <input
              id="f-search"
              type="search"
              value={filters.search}
              onChange={(e) => updateFilter('search', e.target.value)}
              placeholder="Title or description..."
            />
          </div>
        </div>
      </div>

      <div className="card">
        {loading ? (
          <p>Loading tasks...</p>
        ) : !tasksPage || tasksPage.items.length === 0 ? (
          <div className="empty-state">No tasks match the current filters.</div>
        ) : (
          <>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Task</th>
                    <th>Project</th>
                    <th>Assignee</th>
                    <th>Priority</th>
                    <th>Status</th>
                    <th>Deadline (UTC)</th>
                    <th>Ver</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {tasksPage.items.map((task) => (
                    <tr key={task.id}>
                      <td>
                        <Link to={`/tasks/${task.id}`} style={{ fontWeight: 600 }}>
                          #{task.id} {task.title}
                        </Link>
                        {task.overdue && (
                          <div style={{ marginTop: '0.25rem' }}>
                            <OverdueBadge overdue={task.overdue} />
                          </div>
                        )}
                      </td>
                      <td>
                        {task.projectName}
                        {task.projectArchived && (
                          <div>
                            <span className="badge badge-slate">Archived</span>
                          </div>
                        )}
                      </td>
                      <td>{task.assigneeName}</td>
                      <td>
                        <PriorityBadge priority={task.priority} />
                      </td>
                      <td>
                        <StatusBadge status={task.status} />
                      </td>
                      <td className="mono">{formatUtcTimestamp(task.deadline)}</td>
                      <td className="mono">v{task.version}</td>
                      <td>
                        <div className="btn-row">
                          <select
                            aria-label={`Update status for task ${task.id}`}
                            value={task.status}
                            disabled={task.projectArchived}
                            onChange={(e) => handleQuickStatusChange(task, e.target.value)}
                            style={{ width: 'auto', padding: '0.28rem 0.5rem', fontSize: '0.82rem' }}
                          >
                            {STATUS_OPTIONS.map((s) => (
                              <option key={s} value={s}>{s}</option>
                            ))}
                          </select>
                          <Link to={`/tasks/${task.id}`} className="btn btn-secondary btn-sm">
                            Open
                          </Link>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="pagination-bar">
              <span>
                Page {tasksPage.page + 1} of {Math.max(tasksPage.totalPages, 1)} ({tasksPage.totalElements} tasks)
              </span>
              <div className="btn-row">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!tasksPage.hasPrevious}
                  onClick={() => setFilters((prev) => ({ ...prev, page: prev.page - 1 }))}
                >
                  Previous
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!tasksPage.hasNext}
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
