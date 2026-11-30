import React from 'react';

const STATUS_CLASS = {
  'To Do': 'badge badge-slate',
  'In Progress': 'badge badge-blue',
  Review: 'badge badge-amber',
  Completed: 'badge badge-green',
};

const PRIORITY_CLASS = {
  Low: 'badge badge-slate',
  Medium: 'badge badge-blue',
  High: 'badge badge-amber',
  Critical: 'badge badge-red',
};

const ROLE_CLASS = {
  ADMIN: 'badge badge-purple',
  MANAGER: 'badge badge-blue',
  EMPLOYEE: 'badge badge-green',
};

export function StatusBadge({ status }) {
  return <span className={STATUS_CLASS[status] || 'badge badge-slate'}>{status}</span>;
}

export function PriorityBadge({ priority }) {
  return <span className={PRIORITY_CLASS[priority] || 'badge badge-slate'}>{priority}</span>;
}

export function RoleBadge({ role }) {
  return <span className={ROLE_CLASS[role] || 'badge badge-slate'}>{role}</span>;
}

export function OverdueBadge({ overdue }) {
  if (!overdue) return null;
  return <span className="badge badge-red">OVERDUE</span>;
}
