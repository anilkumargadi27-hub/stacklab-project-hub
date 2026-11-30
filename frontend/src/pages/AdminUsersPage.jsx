import React, { useCallback, useEffect, useState } from 'react';
import { api, formatUtcTimestamp } from '../api/client';
import { RoleBadge } from '../components/StatusBadges';
import { useAuth } from '../context/AuthContext';

export default function AdminUsersPage() {
  const { user: currentUser } = useAuth();
  const [usersPage, setUsersPage] = useState(null);
  const [filters, setFilters] = useState({ role: '', active: '', search: '', page: 0, size: 15 });
  const [createForm, setCreateForm] = useState({
    fullName: '',
    email: '',
    password: '',
    role: 'MANAGER',
  });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const loadUsers = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.listUsers(filters);
      setUsersPage(res);
    } catch (err) {
      setError(err.message || 'Failed to load users');
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    loadUsers();
  }, [loadUsers]);

  const handleCreateUser = async (e) => {
    e.preventDefault();
    setError('');
    setBanner('');
    try {
      const created = await api.createUser(createForm);
      setBanner(`Created ${created.role} account for ${created.fullName} (${created.email}).`);
      setCreateForm({ fullName: '', email: '', password: '', role: 'MANAGER' });
      await loadUsers();
    } catch (err) {
      setError(err.message || 'Failed to create user');
    }
  };

  const handleRoleChange = async (target, newRole) => {
    if (newRole === target.role) return;
    setError('');
    setBanner('');
    try {
      const updated = await api.updateUser(target.id, { role: newRole });
      setBanner(`Updated ${updated.fullName}'s role to ${updated.role}.`);
      await loadUsers();
    } catch (err) {
      setError(err.message || 'Could not change user role');
    }
  };

  const handleToggleActive = async (target) => {
    setError('');
    setBanner('');
    try {
      const updated = await api.updateUser(target.id, { active: !target.active });
      setBanner(
        updated.active
          ? `Reactivated ${updated.fullName}.`
          : `Deactivated ${updated.fullName}. Existing tokens are now rejected immediately.`
      );
      await loadUsers();
    } catch (err) {
      setError(err.message || 'Could not update activation status');
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>User Management</h1>
          <p className="page-subtitle">
            Administrator directory for provisioning accounts, assigning roles, and deactivating access.
          </p>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {banner && <div className="alert alert-success">{banner}</div>}

      <div className="card">
        <h2>Create User</h2>
        <form onSubmit={handleCreateUser}>
          <div className="form-grid">
            <div className="field">
              <label htmlFor="cu-name">Full Name</label>
              <input
                id="cu-name"
                required
                minLength={2}
                value={createForm.fullName}
                onChange={(e) => setCreateForm({ ...createForm, fullName: e.target.value })}
                placeholder="Priya Nair"
              />
            </div>
            <div className="field">
              <label htmlFor="cu-email">Email</label>
              <input
                id="cu-email"
                type="email"
                required
                value={createForm.email}
                onChange={(e) => setCreateForm({ ...createForm, email: e.target.value })}
                placeholder="manager@company.com"
              />
            </div>
            <div className="field">
              <label htmlFor="cu-pass">Temporary Password</label>
              <input
                id="cu-pass"
                type="password"
                required
                minLength={8}
                maxLength={72}
                value={createForm.password}
                onChange={(e) => setCreateForm({ ...createForm, password: e.target.value })}
                placeholder="Min 8 characters"
              />
            </div>
            <div className="field">
              <label htmlFor="cu-role">Role</label>
              <select
                id="cu-role"
                value={createForm.role}
                onChange={(e) => setCreateForm({ ...createForm, role: e.target.value })}
              >
                <option value="EMPLOYEE">EMPLOYEE</option>
                <option value="MANAGER">MANAGER</option>
                <option value="ADMIN">ADMIN</option>
              </select>
            </div>
          </div>
          <button type="submit" className="btn btn-primary">Create User</button>
        </form>
      </div>

      <div className="card">
        <div className="filters-bar" style={{ marginBottom: '0.85rem' }}>
          <div>
            <label htmlFor="fu-role">Role</label>
            <select
              id="fu-role"
              value={filters.role}
              onChange={(e) => setFilters({ ...filters, role: e.target.value, page: 0 })}
            >
              <option value="">All Roles</option>
              <option value="ADMIN">ADMIN</option>
              <option value="MANAGER">MANAGER</option>
              <option value="EMPLOYEE">EMPLOYEE</option>
            </select>
          </div>
          <div>
            <label htmlFor="fu-active">Account State</label>
            <select
              id="fu-active"
              value={filters.active}
              onChange={(e) => setFilters({ ...filters, active: e.target.value, page: 0 })}
            >
              <option value="">All</option>
              <option value="true">Active</option>
              <option value="false">Deactivated</option>
            </select>
          </div>
          <div>
            <label htmlFor="fu-search">Search</label>
            <input
              id="fu-search"
              type="search"
              value={filters.search}
              onChange={(e) => setFilters({ ...filters, search: e.target.value, page: 0 })}
              placeholder="Name or email..."
            />
          </div>
        </div>

        {loading ? (
          <p>Loading users...</p>
        ) : !usersPage || usersPage.items.length === 0 ? (
          <div className="empty-state">No users found.</div>
        ) : (
          <>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Name</th>
                    <th>Email</th>
                    <th>Role</th>
                    <th>Status</th>
                    <th>Created (UTC)</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {usersPage.items.map((u) => (
                    <tr key={u.id}>
                      <td className="mono">#{u.id}</td>
                      <td><strong>{u.fullName}</strong></td>
                      <td>{u.email}</td>
                      <td><RoleBadge role={u.role} /></td>
                      <td>
                        <span className={`badge ${u.active ? 'badge-green' : 'badge-red'}`}>
                          {u.active ? 'Active' : 'Deactivated'}
                        </span>
                      </td>
                      <td className="mono">{formatUtcTimestamp(u.createdAt)}</td>
                      <td>
                        <div className="btn-row">
                          <select
                            aria-label={`Change role for ${u.fullName}`}
                            value={u.role}
                            onChange={(e) => handleRoleChange(u, e.target.value)}
                            style={{ width: 'auto', padding: '0.28rem 0.5rem', fontSize: '0.82rem' }}
                          >
                            <option value="EMPLOYEE">EMPLOYEE</option>
                            <option value="MANAGER">MANAGER</option>
                            <option value="ADMIN">ADMIN</option>
                          </select>
                          <button
                            type="button"
                            className={`btn btn-sm ${u.active ? 'btn-danger' : 'btn-secondary'}`}
                            disabled={u.id === currentUser?.id && u.active}
                            onClick={() => handleToggleActive(u)}
                          >
                            {u.active ? 'Deactivate' : 'Reactivate'}
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="pagination-bar">
              <span>Page {usersPage.page + 1} of {Math.max(usersPage.totalPages, 1)} ({usersPage.totalElements} users)</span>
              <div className="btn-row">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!usersPage.hasPrevious}
                  onClick={() => setFilters((prev) => ({ ...prev, page: prev.page - 1 }))}
                >
                  Previous
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={!usersPage.hasNext}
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
