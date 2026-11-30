import React, { useCallback, useEffect, useState } from 'react';
import { api, formatUtcTimestamp } from '../api/client';
import { useAuth } from '../context/AuthContext';

export default function ProjectsPage() {
  const { user } = useAuth();
  const isAdmin = user?.role === 'ADMIN';

  const [projectsPage, setProjectsPage] = useState(null);
  const [managers, setManagers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [filters, setFilters] = useState({ archived: '', search: '', page: 0, size: 10 });
  const [createForm, setCreateForm] = useState({ name: '', description: '', managerId: '' });
  const [editingId, setEditingId] = useState(null);
  const [editForm, setEditForm] = useState({ name: '', description: '', managerId: '' });

  const loadProjects = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.listProjects(filters);
      setProjectsPage(res);
    } catch (err) {
      setError(err.message || 'Failed to load projects');
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    loadProjects();
  }, [loadProjects]);

  useEffect(() => {
    if (!isAdmin) return;
    api.listAssignees()
      .then((users) => setManagers(users.filter((u) => u.role === 'MANAGER' || u.role === 'ADMIN')))
      .catch(() => {});
  }, [isAdmin]);

  const handleCreate = async (e) => {
    e.preventDefault();
    setError('');
    setBanner('');
    try {
      const created = await api.createProject({
        name: createForm.name,
        description: createForm.description || null,
        managerId: createForm.managerId ? Number(createForm.managerId) : null,
      });
      setBanner(`Created project '${created.name}' managed by ${created.managerName}.`);
      setCreateForm({ name: '', description: '', managerId: '' });
      await loadProjects();
    } catch (err) {
      setError(err.message || 'Could not create project');
    }
  };

  const handleToggleArchive = async (project) => {
    setError('');
    setBanner('');
    try {
      const updated = await api.updateProject(project.id, { archived: !project.archived });
      setBanner(
        updated.archived
          ? `Archived project '${updated.name}' (tasks are now read-only).`
          : `Unarchived project '${updated.name}'.`
      );
      await loadProjects();
    } catch (err) {
      setError(err.message || 'Could not update project');
    }
  };

  const startEdit = (project) => {
    setEditingId(project.id);
    setEditForm({
      name: project.name,
      description: project.description || '',
      managerId: String(project.managerId),
    });
  };

  const saveEdit = async (e) => {
    e.preventDefault();
    setError('');
    setBanner('');
    try {
      const payload = {
        name: editForm.name,
        description: editForm.description,
        ...(isAdmin && editForm.managerId ? { managerId: Number(editForm.managerId) } : {}),
      };
      const updated = await api.updateProject(editingId, payload);
      setBanner(`Updated project '${updated.name}'.`);
      setEditingId(null);
      await loadProjects();
    } catch (err) {
      setError(err.message || 'Could not update project');
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Projects</h1>
          <p className="page-subtitle">
            {isAdmin
              ? 'Manage all projects, assign project managers, and archive completed initiatives.'
              : 'Create and manage projects you own. Archived projects reject task changes.'}
          </p>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {banner && <div className="alert alert-success">{banner}</div>}

      <div className="card">
        <h2>Create Project</h2>
        <form onSubmit={handleCreate}>
          <div className="form-grid">
            <div className="field">
              <label htmlFor="proj-name">Project Name</label>
              <input
                id="proj-name"
                required
                minLength={2}
                value={createForm.name}
                onChange={(e) => setCreateForm({ ...createForm, name: e.target.value })}
                placeholder="Customer Billing Revamp"
              />
            </div>
            {isAdmin && (
              <div className="field">
                <label htmlFor="proj-mgr">Assign Manager (optional)</label>
                <select
                  id="proj-mgr"
                  value={createForm.managerId}
                  onChange={(e) => setCreateForm({ ...createForm, managerId: e.target.value })}
                >
                  <option value="">Default to current Admin</option>
                  {managers.map((m) => (
                    <option key={m.id} value={m.id}>
                      {m.fullName} ({m.role})
                    </option>
                  ))}
                </select>
              </div>
            )}
            <div className="field">
              <label htmlFor="proj-desc">Description</label>
              <input
                id="proj-desc"
                value={createForm.description}
                onChange={(e) => setCreateForm({ ...createForm, description: e.target.value })}
                placeholder="Brief project scope"
              />
            </div>
          </div>
          <button type="submit" className="btn btn-primary">Create Project</button>
        </form>
      </div>

      {editingId && (
        <div className="card">
          <h2>Edit Project #{editingId}</h2>
          <form onSubmit={saveEdit}>
            <div className="form-grid">
              <div className="field">
                <label htmlFor="ep-name">Name</label>
                <input
                  id="ep-name"
                  required
                  value={editForm.name}
                  onChange={(e) => setEditForm({ ...editForm, name: e.target.value })}
                />
              </div>
              {isAdmin && (
                <div className="field">
                  <label htmlFor="ep-mgr">Manager</label>
                  <select
                    id="ep-mgr"
                    value={editForm.managerId}
                    onChange={(e) => setEditForm({ ...editForm, managerId: e.target.value })}
                  >
                    {managers.map((m) => (
                      <option key={m.id} value={m.id}>{m.fullName} ({m.role})</option>
                    ))}
                  </select>
                </div>
              )}
              <div className="field">
                <label htmlFor="ep-desc">Description</label>
                <input
                  id="ep-desc"
                  value={editForm.description}
                  onChange={(e) => setEditForm({ ...editForm, description: e.target.value })}
                />
              </div>
            </div>
            <div className="btn-row">
              <button type="submit" className="btn btn-primary">Save Project</button>
              <button type="button" className="btn btn-secondary" onClick={() => setEditingId(null)}>Cancel</button>
            </div>
          </form>
        </div>
      )}

      <div className="card">
        <div className="filters-bar" style={{ marginBottom: '0.85rem' }}>
          <div>
            <label htmlFor="fp-arch">Status</label>
            <select
              id="fp-arch"
              value={filters.archived}
              onChange={(e) => setFilters({ ...filters, archived: e.target.value, page: 0 })}
            >
              <option value="">All Projects</option>
              <option value="false">Active Only</option>
              <option value="true">Archived Only</option>
            </select>
          </div>
          <div>
            <label htmlFor="fp-search">Search</label>
            <input
              id="fp-search"
              type="search"
              value={filters.search}
              onChange={(e) => setFilters({ ...filters, search: e.target.value, page: 0 })}
              placeholder="Search name or description..."
            />
          </div>
        </div>

        {loading ? (
          <p>Loading projects...</p>
        ) : !projectsPage || projectsPage.items.length === 0 ? (
          <div className="empty-state">No projects found.</div>
        ) : (
          <>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Project</th>
                    <th>Manager</th>
                    <th>State</th>
                    <th>Updated (UTC)</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {projectsPage.items.map((p) => (
                    <tr key={p.id}>
                      <td className="mono">#{p.id}</td>
                      <td>
                        <strong>{p.name}</strong>
                        {p.description && <div style={{ color: 'var(--muted)', fontSize: '0.84rem' }}>{p.description}</div>}
                      </td>
                      <td>{p.managerName}</td>
                      <td>
                        <span className={`badge ${p.archived ? 'badge-slate' : 'badge-green'}`}>
                          {p.archived ? 'Archived' : 'Active'}
                        </span>
                      </td>
                      <td className="mono">{formatUtcTimestamp(p.updatedAt)}</td>
                      <td>
                        <div className="btn-row">
                          {!p.archived && (
                            <button type="button" className="btn btn-secondary btn-sm" onClick={() => startEdit(p)}>
                              Edit
                            </button>
                          )}
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => handleToggleArchive(p)}
                          >
                            {p.archived ? 'Unarchive' : 'Archive'}
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="pagination-bar">
              <span>Page {projectsPage.page + 1} of {Math.max(projectsPage.totalPages, 1)} ({projectsPage.totalElements} projects)</span>
              <div className="btn-row">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!projectsPage.hasPrevious}
                  onClick={() => setFilters((prev) => ({ ...prev, page: prev.page - 1 }))}
                >
                  Previous
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!projectsPage.hasNext}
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
