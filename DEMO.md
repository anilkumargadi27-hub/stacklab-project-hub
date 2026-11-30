# Stacklab Project Hub — 4 to 5 Minute Interview & Reviewer Demo Script

**Format:** Spoken walkthrough in simple English using one continuous project (**Q4 Release Readiness**) and one task (**Audit webhook retry policy**) across all five steps.

---

## Setup Before Recording (30 seconds before hitting Record)

1. Start the application (locally or open your deployed URL) with an initial Admin and Manager account already created via bootstrap/admin user management (do **not** type or show real secrets or production passwords on screen).
2. Keep two browser windows or tabs ready:
   - **Window A (Manager session)** signed in as the Manager (`Maya Rao`).
   - **Window B (Employee session / Private window)** open at `/register` for the new Employee.
3. Also keep `/swagger-ui.html` open in a background tab if you want to show the OpenAPI schema briefly.

---

## Step 1: Register an Employee, Log In, and Show a Role Restriction (~50 seconds)

### What you click or call
1. In **Window B**, open `/register`.
2. Enter:
   - **Full Name:** `Aarav Mehta`
   - **Work Email:** `aarav.demo@stacklab.local`
   - **Password:** choose a temporary demo password (`8+` characters)
3. Click **Create Employee Account** (`POST /api/auth/register`).
4. Note the top-right user badge showing `Aarav Mehta` and `EMPLOYEE`, and notice the navigation bar only exposes **My Tasks**, **Notifications**, **Activity**, and **API Docs**.
5. Optional quick API check in Swagger UI or browser DevTools / curl: send `GET /api/users` or `GET /api/projects` or `POST /api/auth/register` with `"role": "ADMIN"` using Aarav's Employee token.

### What you say
> "I'm starting on the public registration page of Stacklab Project Hub. Anyone registering publicly always gets the `EMPLOYEE` role—if a caller tries to send `ADMIN` or `MANAGER` in the payload, the backend rejects it with `403 Forbidden`. Now I'm signed in as Aarav, an Employee. Notice that the navigation hides Admin and Manager tools, and even if someone calls `/api/users`, `/api/projects`, or `/api/analytics/overview` directly with Aarav's JWT, the server enforces authorization and returns `403 Forbidden`."

### What the reviewer should see
- Account creation succeeds and redirects to **My Tasks** (`/tasks`) with an empty state (0 tasks yet).
- The top bar displays the `EMPLOYEE` role badge.
- Direct API call to a restricted endpoint (`GET /api/projects` or `GET /api/users`) returns HTTP `403 Forbidden` with structured JSON error `"ACCESS_DENIED"`.

---

## Step 2: As Manager, Create a Project and Assign a Task with a Past Deadline (~60 seconds)

### What you click or call
1. Switch to **Window A** (signed in as Manager `Maya Rao`).
2. Click **Projects** in the top navigation (`/projects`).
3. Under **Create Project**, enter:
   - **Project Name:** `Q4 Release Readiness`
   - **Description:** `Core backend security, migration, and workflow checks`
4. Click **Create Project** (`POST /api/projects`).
5. Click **Tasks** in the top navigation (`/tasks`), then click **+ New Task**.
6. Fill in the form:
   - **Title:** `Audit webhook retry policy`
   - **Project:** `Q4 Release Readiness`
   - **Assignee:** `Aarav Mehta (EMPLOYEE)`
   - **Deadline:** pick **yesterday's date and time** (e.g., 24 hours in the past)
   - **Priority:** `Critical`
   - **Initial Status:** `To Do`
7. Click **Create Task** (`POST /api/tasks`).

### What you say
> "Now I'm logged in as Maya, a Manager. I create a new project called `Q4 Release Readiness`, which is automatically owned by Maya. Next, I assign our example task—`Audit webhook retry policy`—to Aarav with Priority `Critical` and a deadline in the past. In the same database transaction, the backend saves the task at version `v1`, inserts an in-app notification for Aarav, and writes `TASK_CREATED` and `TASK_ASSIGNED` audit entries."

### What the reviewer should see
- Project `Q4 Release Readiness` appears as **Active** managed by `Maya Rao`.
- Task `#id Audit webhook retry policy` appears in the task table with a red **OVERDUE** badge, **Critical** priority pill, **To Do** status pill, and version **`v1`**.

---

## Step 3: As Employee, Open the Assignment Notification and Show the Overdue Task (~45 seconds)

### What you click or call
1. Switch back to **Window B** (Employee `Aarav Mehta`) and refresh or click **Notifications**.
2. Notice the red unread badge **`1`** next to **Notifications** in the top bar.
3. On `/notifications`, inspect the unread notification (`"Maya Rao assigned you task '...' in project 'Q4 Release Readiness'"`).
4. Click **Mark Read** (`PATCH /api/notifications/{id}/read`), then click **Open Task #id** to navigate to `/tasks/{id}`.

### What you say
> "Back in Aarav's Employee session, the unread notification counter immediately shows `1`. Opening Notifications shows the assignment alert created in the exact same transaction as the task. Aarav can only read and mark his own notifications as read. Clicking `Open Task` takes us straight to the task detail screen, where the calculated overdue rule—`deadline < current UTC time AND status != Completed`—dynamically flags the task as `OVERDUE` without relying on a stale background flag."

### What the reviewer should see
- Unread badge transitions from `1` to `0` when marked read, and the notification row shows `Read` with its UTC `readAt` timestamp.
- Task Detail shows **Loaded Version: `v1`**, the red **`OVERDUE`** badge, the past UTC deadline, and the read-only Employee notice explaining that Employees can only change **Status**.

---

## Step 4: Complete the Task, Show Completion Timestamp, Activity, and Updated Analytics (~60 seconds)

### What you click or call
1. Still in **Window B** on `/tasks/{id}`, change **Status** from `To Do` to `Completed` and click **Save Changes (v1)** (`PATCH /api/tasks/{id}`).
2. Observe the updated Task Detail metadata and scroll down to **Task Activity History**.
3. Switch to **Window A** (Manager `Maya Rao`) and click **Analytics** (`/analytics`).

### What you say
> "Now Aarav completes the task by changing Status to `Completed` and saving. Notice three things happen atomically: the `OVERDUE` badge disappears, `completedAt` records the exact UTC completion timestamp, and the Task Activity History appends `TASK_COMPLETED` while advancing the task to version `v2`. Switching over to the Manager's Analytics view, these counts come directly from real PostgreSQL aggregations—showing `Q4 Release Readiness`, `1` completed task, `0` overdue tasks, and Aarav at `100.0%` completion."

### What the reviewer should see
- Status changes to **Completed**, `OVERDUE` badge disappears, `Completed At` displays a UTC timestamp, and version increments to **`v2`**.
- **Task Activity History** lists `TASK_CREATED`, `TASK_ASSIGNED`, and `TASK_COMPLETED`.
- On **Analytics** (`/analytics`), `Completed Tasks` increments, `Overdue Tasks` drops, `Tasks by Status` shows `Completed`, and the Employee Completion Performance table updates Aarav's percentage from real SQL data.

---

## Step 5: Two-Tab Concurrent Edit Conflict & Reload (~60 seconds)

### What you click or call
1. In **Window A** (Manager `Maya Rao`), open the task detail page `/tasks/{id}` (note **Loaded Version: `v2`**).
2. Duplicate the browser tab (open the exact same URL `/tasks/{id}` in **Tab 2** of Window A, so **both Tab 1 and Tab 2 hold Loaded Version `v2`**).
3. In **Tab 1**:
   - Change **Title** to `Audit webhook retry policy (Phase 1 verified)`
   - Change **Status** to `In Progress` (demonstrating reopening also clears `completedAt`)
   - Click **Save Changes (v2)**.
4. Immediately switch to **Tab 2** (which still holds **Loaded Version `v2`**!):
   - Change **Title** to `Audit webhook retry policy (Tab 2 overwrite attempt)`
   - Click **Save Changes (v2)**.
5. Observe the **Concurrent Edit Conflict (HTTP 409)** alert in **Tab 2**.
6. Click **Reload Latest Task** in **Tab 2**.

### What you say
> "Finally, here is our optimistic locking concurrency check across two simultaneous Manager tabs. Both Tab 1 and Tab 2 opened the task at version `v2`. In Tab 1, Maya edits the title and reopens the task to `In Progress`; the PostgreSQL `UPDATE ... WHERE id = ? AND version = 2` succeeds and advances the row to `v3`. Now in Tab 2—which still holds stale version `v2`—Maya tries to save a different edit. The database rejects it with `0` rows updated, returning HTTP `409 Conflict` with zero partial notifications or activity entries. Clicking `Reload Latest Task` fetches `v3` from the database, showing Tab 1's winning edit intact so Maya can decide cleanly how to proceed."

### What the reviewer should see
- **Tab 1** saves cleanly (`200 OK`) and advances to **`v3`**.
- **Tab 2** shows the **`Concurrent Edit Conflict (HTTP 409)`** warning explaining expected `v2` vs current `v3`.
- Clicking **Reload Latest Task** updates **Tab 2** to **`v3`** with Tab 1's saved title (`Audit webhook retry policy (Phase 1 verified)`) and `In Progress` status.
- Optional wrap-up: point out **API Docs** (`/swagger-ui.html`) in the top bar and summarize test coverage.
