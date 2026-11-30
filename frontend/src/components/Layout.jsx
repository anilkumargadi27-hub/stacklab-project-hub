import React from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { RoleBadge } from './StatusBadges';

export default function Layout() {
  const { user, unreadCount, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';
  const isAdmin = user?.role === 'ADMIN';

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-brand">
          <span>Stacklab Project Hub</span>
        </div>

        <nav className="topbar-nav" aria-label="Main navigation">
          <NavLink to="/tasks" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            {user?.role === 'EMPLOYEE' ? 'My Tasks' : 'Tasks'}
          </NavLink>

          {isManagerOrAdmin && (
            <NavLink to="/projects" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
              Projects
            </NavLink>
          )}

          {isManagerOrAdmin && (
            <NavLink to="/analytics" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
              Analytics
            </NavLink>
          )}

          <NavLink to="/notifications" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            Notifications
            {unreadCount > 0 && <span className="unread-pill">{unreadCount}</span>}
          </NavLink>

          <NavLink to="/activity" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            Activity
          </NavLink>

          {isAdmin && (
            <NavLink to="/admin/users" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
              Users
            </NavLink>
          )}

          <a href="/swagger-ui.html" target="_blank" rel="noreferrer" className="nav-link">
            API Docs
          </a>
        </nav>

        <div className="topbar-user">
          <span>{user?.fullName}</span>
          <RoleBadge role={user?.role} />
          <button type="button" className="btn btn-secondary btn-sm" onClick={handleLogout}>
            Logout
          </button>
        </div>
      </header>

      <main className="main-content">
        <Outlet />
      </main>
    </div>
  );
}
