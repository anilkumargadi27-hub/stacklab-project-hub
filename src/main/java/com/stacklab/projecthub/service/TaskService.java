package com.stacklab.projecthub.service;

import com.stacklab.projecthub.domain.entity.Project;
import com.stacklab.projecthub.domain.entity.Task;
import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.*;
import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.dto.task.CreateTaskRequest;
import com.stacklab.projecthub.dto.task.TaskResponse;
import com.stacklab.projecthub.dto.task.UpdateTaskRequest;
import com.stacklab.projecthub.exception.ApiException;
import com.stacklab.projecthub.exception.OptimisticConflictException;
import com.stacklab.projecthub.repository.PaginationUtils;
import com.stacklab.projecthub.repository.ProjectRepository;
import com.stacklab.projecthub.repository.TaskRepository;
import com.stacklab.projecthub.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
public class TaskService {

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "id", "id",
            "title", "title",
            "deadline", "deadline",
            "priority", "priority",
            "status", "status",
            "createdAt", "createdAt",
            "updatedAt", "updatedAt",
            "completedAt", "completedAt"
    );

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final ActivityLogService activityLogService;
    private final Clock clock;

    public TaskService(
            TaskRepository taskRepository,
            ProjectRepository projectRepository,
            UserRepository userRepository,
            NotificationService notificationService,
            ActivityLogService activityLogService,
            Clock clock) {
        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.activityLogService = activityLogService;
        this.clock = clock;
    }

    @Transactional
    public TaskResponse createTask(User caller, CreateTaskRequest request) {
        if (caller.getRole() != UserRole.ADMIN && caller.getRole() != UserRole.MANAGER) {
            throw ApiException.forbidden("ACCESS_DENIED", "Only Admins and Managers can create tasks");
        }

        Project project = projectRepository.findWithManagerById(request.projectId())
                .orElseThrow(() -> ApiException.notFound("Project with id " + request.projectId() + " was not found"));

        if (caller.getRole() == UserRole.MANAGER && !project.getManager().getId().equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Managers can only create tasks inside projects they own");
        }
        if (project.isArchived()) {
            throw ApiException.conflict("ARCHIVED_PROJECT",
                    "Cannot create tasks in an archived project");
        }

        User assignee = resolveActiveAssignee(request.assigneeId());
        Instant now = clock.instant();
        TaskStatus initialStatus = request.status() != null ? request.status() : TaskStatus.TODO;
        String description = request.description() != null ? request.description().trim() : null;

        Task task = new Task(
                request.title().trim(),
                description,
                project,
                assignee,
                request.deadline(),
                request.priority(),
                initialStatus,
                now
        );
        Task saved = taskRepository.save(task);

        notificationService.notifyTaskAssigned(assignee, saved, caller, false, now);

        activityLogService.record(
                caller,
                project.getId(),
                saved.getId(),
                ActivityEntityType.TASK,
                saved.getId(),
                ActivityAction.TASK_CREATED,
                "Created task '" + saved.getTitle() + "'",
                "project=" + project.getName() + ", priority=" + saved.getPriority().getLabel()
                        + ", status=" + saved.getStatus().getLabel()
        );
        activityLogService.record(
                caller,
                project.getId(),
                saved.getId(),
                ActivityEntityType.TASK,
                saved.getId(),
                ActivityAction.TASK_ASSIGNED,
                "Assigned task '" + saved.getTitle() + "' to " + assignee.getFullName(),
                "assigneeId=" + assignee.getId()
        );
        if (initialStatus == TaskStatus.COMPLETED) {
            activityLogService.record(
                    caller,
                    project.getId(),
                    saved.getId(),
                    ActivityEntityType.TASK,
                    saved.getId(),
                    ActivityAction.TASK_COMPLETED,
                    "Completed task '" + saved.getTitle() + "' on creation",
                    "completedAt=" + saved.getCompletedAt()
            );
        }

        return TaskResponse.from(saved, now);
    }

    @Transactional(readOnly = true)
    public PagedResponse<TaskResponse> listTasks(
            User caller,
            Long projectId,
            Long assigneeId,
            TaskStatus status,
            TaskPriority priority,
            Boolean overdue,
            String search,
            int page,
            int size,
            String sortBy,
            String sortDir) {

        validateListAccess(caller, projectId, assigneeId);

        String resolvedSortBy = (sortBy == null || sortBy.isBlank()) ? "id" : sortBy.trim();
        String resolvedSortDir = (sortDir == null || sortDir.isBlank()) ? "asc" : sortDir.trim().toLowerCase();
        Pageable pageable = PaginationUtils.buildPageable(
                page, size, resolvedSortBy, resolvedSortDir, "id", SORT_FIELDS);

        Instant now = clock.instant();
        Long scopedAssigneeId = caller.getRole() == UserRole.EMPLOYEE ? caller.getId() : assigneeId;
        Long scopedManagerId = caller.getRole() == UserRole.MANAGER ? caller.getId() : null;

        Specification<Task> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (scopedManagerId != null) {
                predicates.add(cb.equal(root.get("project").get("manager").get("id"), scopedManagerId));
            }
            if (projectId != null) {
                predicates.add(cb.equal(root.get("project").get("id"), projectId));
            }
            if (scopedAssigneeId != null) {
                predicates.add(cb.equal(root.get("assignee").get("id"), scopedAssigneeId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (Boolean.TRUE.equals(overdue)) {
                predicates.add(cb.notEqual(root.get("status"), TaskStatus.COMPLETED));
                predicates.add(cb.lessThan(root.get("deadline"), now));
            } else if (Boolean.FALSE.equals(overdue)) {
                predicates.add(cb.or(
                        cb.equal(root.get("status"), TaskStatus.COMPLETED),
                        cb.greaterThanOrEqualTo(root.get("deadline"), now)
                ));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<TaskResponse> result = taskRepository.findAll(spec, pageable)
                .map(task -> TaskResponse.from(task, now));
        return PaginationUtils.toPagedResponse(result, resolvedSortBy, resolvedSortDir);
    }

    @Transactional(readOnly = true)
    public TaskResponse getTask(User caller, Long taskId) {
        Task task = taskRepository.findWithDetailsById(taskId)
                .orElseThrow(() -> ApiException.notFound("Task with id " + taskId + " was not found"));
        enforceTaskReadAccess(caller, task);
        return TaskResponse.from(task, clock.instant());
    }

    @Transactional
    public TaskResponse updateTask(User caller, Long taskId, UpdateTaskRequest request) {
        Task existing = taskRepository.findWithDetailsById(taskId)
                .orElseThrow(() -> ApiException.notFound("Task with id " + taskId + " was not found"));

        enforceTaskEditAccess(caller, existing, request);

        if (existing.getProject().isArchived()) {
            throw ApiException.conflict("ARCHIVED_PROJECT",
                    "Cannot modify tasks inside an archived project");
        }

        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new OptimisticConflictException(
                    "Task #" + taskId + " was updated by someone else (expected version "
                            + request.version() + ", current version " + existing.getVersion()
                            + "). Reload the latest task before saving.",
                    existing.getVersion()
            );
        }

        Project targetProject = existing.getProject();
        if (request.projectId() != null && !request.projectId().equals(existing.getProject().getId())) {
            targetProject = projectRepository.findWithManagerById(request.projectId())
                    .orElseThrow(() -> ApiException.notFound("Target project with id " + request.projectId() + " was not found"));
            if (caller.getRole() == UserRole.MANAGER && !targetProject.getManager().getId().equals(caller.getId())) {
                throw ApiException.forbidden("ACCESS_DENIED",
                        "Managers cannot move tasks into a project they do not own");
            }
            if (targetProject.isArchived()) {
                throw ApiException.conflict("ARCHIVED_PROJECT",
                        "Cannot move a task into an archived project");
            }
        }

        User targetAssignee = existing.getAssignee();
        boolean assigneeChanged = false;
        if (request.assigneeId() != null && !request.assigneeId().equals(existing.getAssignee().getId())) {
            targetAssignee = resolveActiveAssignee(request.assigneeId());
            assigneeChanged = true;
        }

        String newTitle = existing.getTitle();
        boolean contentChanged = false;
        if (request.title() != null) {
            String trimmedTitle = request.title().trim();
            if (trimmedTitle.length() < 2) {
                throw ApiException.badRequest("VALIDATION_FAILED", "Task title must be at least 2 characters");
            }
            if (!trimmedTitle.equals(existing.getTitle())) {
                newTitle = trimmedTitle;
                contentChanged = true;
            }
        }

        String newDescription = existing.getDescription();
        if (request.description() != null) {
            String trimmedDesc = request.description().trim();
            if (!Objects.equals(trimmedDesc, existing.getDescription())) {
                newDescription = trimmedDesc;
                contentChanged = true;
            }
        }

        Instant newDeadline = request.deadline() != null ? request.deadline() : existing.getDeadline();
        if (!Objects.equals(newDeadline, existing.getDeadline())) {
            contentChanged = true;
        }

        TaskPriority newPriority = request.priority() != null ? request.priority() : existing.getPriority();
        if (newPriority != existing.getPriority()) {
            contentChanged = true;
        }

        if (!targetProject.getId().equals(existing.getProject().getId())) {
            contentChanged = true;
        }

        TaskStatus oldStatus = existing.getStatus();
        TaskStatus newStatus = request.status() != null ? request.status() : oldStatus;
        Instant now = clock.instant();

        Instant newCompletedAt = computeCompletedAt(oldStatus, newStatus, existing.getCompletedAt(), now);

        int updatedRows = taskRepository.updateWithVersionCheck(
                taskId,
                request.version(),
                newTitle,
                newDescription,
                targetProject.getId(),
                targetAssignee.getId(),
                newDeadline,
                newPriority.name(),
                newStatus.name(),
                newCompletedAt,
                now
        );

        if (updatedRows == 0) {
            Long latestVersion = taskRepository.findById(taskId).map(Task::getVersion).orElse(null);
            throw new OptimisticConflictException(
                    "Task #" + taskId + " was modified concurrently while saving. Reload the latest version and try again.",
                    latestVersion
            );
        }

        Task saved = taskRepository.findWithDetailsById(taskId)
                .orElseThrow(() -> ApiException.notFound("Task with id " + taskId + " was not found after update"));

        if (assigneeChanged) {
            notificationService.notifyTaskAssigned(targetAssignee, saved, caller, true, now);
            activityLogService.record(
                    caller,
                    targetProject.getId(),
                    saved.getId(),
                    ActivityEntityType.TASK,
                    saved.getId(),
                    ActivityAction.TASK_REASSIGNED,
                    "Reassigned task '" + saved.getTitle() + "' to " + targetAssignee.getFullName(),
                    existing.getAssignee().getFullName() + " -> " + targetAssignee.getFullName()
            );
        }

        recordStatusTransitionIfChanged(caller, saved, oldStatus, newStatus, now);

        if (contentChanged) {
            activityLogService.record(
                    caller,
                    targetProject.getId(),
                    saved.getId(),
                    ActivityEntityType.TASK,
                    saved.getId(),
                    ActivityAction.TASK_UPDATED,
                    "Updated task '" + saved.getTitle() + "'",
                    "priority=" + saved.getPriority().getLabel() + ", version=" + saved.getVersion()
            );
        }

        return TaskResponse.from(saved, now);
    }

    @Transactional
    public void deleteTask(User caller, Long taskId, Long version) {
        if (caller.getRole() != UserRole.ADMIN && caller.getRole() != UserRole.MANAGER) {
            throw ApiException.forbidden("ACCESS_DENIED", "Only Admins and Managers can delete tasks");
        }
        if (version == null || version < 1) {
            throw ApiException.badRequest("INVALID_VERSION", "Task version (>= 1) is required to delete a task");
        }

        Task existing = taskRepository.findWithDetailsById(taskId)
                .orElseThrow(() -> ApiException.notFound("Task with id " + taskId + " was not found"));

        if (caller.getRole() == UserRole.MANAGER && !existing.getProject().getManager().getId().equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Managers can only delete tasks in projects they own");
        }
        if (existing.getProject().isArchived()) {
            throw ApiException.conflict("ARCHIVED_PROJECT",
                    "Cannot delete tasks inside an archived project");
        }
        if (!Objects.equals(existing.getVersion(), version)) {
            throw new OptimisticConflictException(
                    "Task #" + taskId + " has version " + existing.getVersion()
                            + ", not " + version + ". Reload before deleting.",
                    existing.getVersion()
            );
        }

        int deleted = taskRepository.deleteWithVersionCheck(taskId, version);
        if (deleted == 0) {
            Long latestVersion = taskRepository.findById(taskId).map(Task::getVersion).orElse(null);
            throw new OptimisticConflictException(
                    "Task #" + taskId + " was modified or deleted concurrently. Reload before retrying.",
                    latestVersion
            );
        }

        activityLogService.record(
                caller,
                existing.getProject().getId(),
                existing.getId(),
                ActivityEntityType.TASK,
                existing.getId(),
                ActivityAction.TASK_DELETED,
                "Deleted task '" + existing.getTitle() + "'",
                "priorStatus=" + existing.getStatus().getLabel() + ", deletedAtVersion=" + version
        );
    }

    private Instant computeCompletedAt(
            TaskStatus oldStatus,
            TaskStatus newStatus,
            Instant existingCompletedAt,
            Instant now) {
        if (newStatus == TaskStatus.COMPLETED) {
            return oldStatus == TaskStatus.COMPLETED && existingCompletedAt != null
                    ? existingCompletedAt
                    : now;
        }
        return null;
    }

    private void recordStatusTransitionIfChanged(
            User caller,
            Task saved,
            TaskStatus oldStatus,
            TaskStatus newStatus,
            Instant now) {
        if (oldStatus == newStatus) {
            return;
        }
        ActivityAction action;
        String summary;
        if (newStatus == TaskStatus.COMPLETED) {
            action = ActivityAction.TASK_COMPLETED;
            summary = "Completed task '" + saved.getTitle() + "'";
        } else if (oldStatus == TaskStatus.COMPLETED) {
            action = ActivityAction.TASK_REOPENED;
            summary = "Reopened task '" + saved.getTitle() + "' (" + newStatus.getLabel() + ")";
        } else {
            action = ActivityAction.TASK_STATUS_CHANGED;
            summary = "Moved task '" + saved.getTitle() + "' to " + newStatus.getLabel();
        }
        activityLogService.record(
                caller,
                saved.getProject().getId(),
                saved.getId(),
                ActivityEntityType.TASK,
                saved.getId(),
                action,
                summary,
                oldStatus.getLabel() + " -> " + newStatus.getLabel()
                        + (saved.getCompletedAt() != null ? ", completedAt=" + saved.getCompletedAt() : "")
        );
    }

    private User resolveActiveAssignee(Long assigneeId) {
        User user = userRepository.findById(assigneeId)
                .orElseThrow(() -> ApiException.notFound("Assignee user with id " + assigneeId + " was not found"));
        if (!user.isActive()) {
            throw ApiException.badRequest("INACTIVE_ASSIGNEE",
                    "Cannot assign a task to a deactivated user");
        }
        return user;
    }

    private void validateListAccess(User caller, Long projectId, Long assigneeId) {
        if (caller.getRole() == UserRole.EMPLOYEE) {
            if (assigneeId != null && !assigneeId.equals(caller.getId())) {
                throw ApiException.forbidden("ACCESS_DENIED",
                        "Employees cannot list tasks assigned to other users");
            }
        } else if (caller.getRole() == UserRole.MANAGER && projectId != null) {
            Project project = projectRepository.findWithManagerById(projectId)
                    .orElseThrow(() -> ApiException.notFound("Project with id " + projectId + " was not found"));
            if (!project.getManager().getId().equals(caller.getId())) {
                throw ApiException.forbidden("ACCESS_DENIED",
                        "Managers cannot list tasks from another manager's project");
            }
        }
    }

    private void enforceTaskReadAccess(User caller, Task task) {
        if (caller.getRole() == UserRole.ADMIN) {
            return;
        }
        if (caller.getRole() == UserRole.MANAGER) {
            if (!task.getProject().getManager().getId().equals(caller.getId())) {
                throw ApiException.forbidden("ACCESS_DENIED",
                        "Managers can only view tasks within projects they own");
            }
            return;
        }
        if (!task.getAssignee().getId().equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Employees can only view tasks assigned to them");
        }
    }

    private void enforceTaskEditAccess(User caller, Task task, UpdateTaskRequest request) {
        if (caller.getRole() == UserRole.ADMIN) {
            return;
        }
        if (caller.getRole() == UserRole.MANAGER) {
            if (!task.getProject().getManager().getId().equals(caller.getId())) {
                throw ApiException.forbidden("ACCESS_DENIED",
                        "Managers can only edit tasks within projects they own");
            }
            return;
        }
        if (!task.getAssignee().getId().equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Employees can only update tasks assigned to them");
        }
        if (request.title() != null
                || request.description() != null
                || request.projectId() != null
                || request.assigneeId() != null
                || request.deadline() != null
                || request.priority() != null) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Employees can only update task status; title, description, assignee, project, deadline, and priority are restricted");
        }
    }
}
