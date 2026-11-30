-- Case-insensitive unique email lookup and role/active user directory filtering
CREATE UNIQUE INDEX ux_users_email_lower ON users (LOWER(email));
CREATE INDEX ix_users_role_active_id ON users (role, active, id);

-- Manager project scope and archive filtering
CREATE INDEX ix_projects_manager_archived_id ON projects (manager_id, archived, id);
CREATE INDEX ix_projects_archived_id ON projects (archived, id);

-- Task filtering, scoped lists, reporting aggregations, and overdue deadline scans
CREATE INDEX ix_tasks_project_status_id ON tasks (project_id, status, id);
CREATE INDEX ix_tasks_assignee_status_id ON tasks (assignee_id, status, id);
CREATE INDEX ix_tasks_priority_status_id ON tasks (priority, status, id);
CREATE INDEX ix_tasks_open_deadline_id ON tasks (deadline, id) WHERE status <> 'COMPLETED';

-- In-app notification inbox and unread badge queries
CREATE INDEX ix_notifications_recipient_read_created ON notifications (recipient_id, is_read, created_at DESC, id DESC);
CREATE INDEX ix_notifications_task_id ON notifications (task_id) WHERE task_id IS NOT NULL;

-- Audit/activity queries globally, by project, and by historical task_id (survives task deletion)
CREATE INDEX ix_activity_logs_created_id ON activity_logs (created_at DESC, id DESC);
CREATE INDEX ix_activity_logs_project_created ON activity_logs (project_id, created_at DESC, id DESC) WHERE project_id IS NOT NULL;
CREATE INDEX ix_activity_logs_task_created ON activity_logs (task_id, created_at DESC, id DESC) WHERE task_id IS NOT NULL;
CREATE INDEX ix_activity_logs_actor_created ON activity_logs (actor_id, created_at DESC, id DESC);
