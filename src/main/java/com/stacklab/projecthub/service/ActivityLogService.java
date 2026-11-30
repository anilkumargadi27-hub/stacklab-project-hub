package com.stacklab.projecthub.service;

import com.stacklab.projecthub.domain.entity.ActivityLog;
import com.stacklab.projecthub.domain.entity.Project;
import com.stacklab.projecthub.domain.entity.Task;
import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.ActivityAction;
import com.stacklab.projecthub.domain.enums.ActivityEntityType;
import com.stacklab.projecthub.domain.enums.UserRole;
import com.stacklab.projecthub.dto.activity.ActivityLogResponse;
import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.exception.ApiException;
import com.stacklab.projecthub.repository.ActivityLogRepository;
import com.stacklab.projecthub.repository.PaginationUtils;
import com.stacklab.projecthub.repository.ProjectRepository;
import com.stacklab.projecthub.repository.TaskRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ActivityLogService {

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "createdAt", "createdAt",
            "id", "id",
            "action", "action"
    );

    private final ActivityLogRepository activityLogRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final Clock clock;

    public ActivityLogService(
            ActivityLogRepository activityLogRepository,
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            Clock clock) {
        this.activityLogRepository = activityLogRepository;
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.clock = clock;
    }

    @Transactional
    public void record(
            User actor,
            Long projectId,
            Long taskId,
            ActivityEntityType entityType,
            Long entityId,
            ActivityAction action,
            String summary,
            String details) {
        ActivityLog entry = new ActivityLog(
                actor,
                projectId,
                taskId,
                entityType,
                entityId,
                action,
                summary,
                details,
                clock.instant()
        );
        activityLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ActivityLogResponse> listActivity(
            User caller,
            Long projectId,
            Long taskId,
            Long actorId,
            ActivityAction action,
            int page,
            int size,
            String sortBy,
            String sortDir) {

        validateFilterAccess(caller, projectId, taskId);

        String resolvedSortBy = (sortBy == null || sortBy.isBlank()) ? "createdAt" : sortBy.trim();
        String resolvedSortDir = (sortDir == null || sortDir.isBlank()) ? "desc" : sortDir.trim().toLowerCase();
        Pageable pageable = PaginationUtils.buildPageable(
                page, size, resolvedSortBy, resolvedSortDir, "createdAt", SORT_FIELDS);

        Specification<ActivityLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (caller.getRole() == UserRole.MANAGER) {
                Subquery<Long> ownedProjectIds = query.subquery(Long.class);
                Root<Project> projectRoot = ownedProjectIds.from(Project.class);
                ownedProjectIds.select(projectRoot.get("id"))
                        .where(cb.equal(projectRoot.get("manager").get("id"), caller.getId()));
                predicates.add(root.get("projectId").in(ownedProjectIds));
            } else if (caller.getRole() == UserRole.EMPLOYEE) {
                Subquery<Long> assignedTaskIds = query.subquery(Long.class);
                Root<Task> taskRoot = assignedTaskIds.from(Task.class);
                assignedTaskIds.select(taskRoot.get("id"))
                        .where(cb.equal(taskRoot.get("assignee").get("id"), caller.getId()));
                predicates.add(root.get("taskId").in(assignedTaskIds));
            }

            if (projectId != null) {
                predicates.add(cb.equal(root.get("projectId"), projectId));
            }
            if (taskId != null) {
                predicates.add(cb.equal(root.get("taskId"), taskId));
            }
            if (actorId != null) {
                predicates.add(cb.equal(root.get("actor").get("id"), actorId));
            }
            if (action != null) {
                predicates.add(cb.equal(root.get("action"), action));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<ActivityLogResponse> result = activityLogRepository.findAll(spec, pageable)
                .map(ActivityLogResponse::from);
        return PaginationUtils.toPagedResponse(result, resolvedSortBy, resolvedSortDir);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ActivityLogResponse> listTaskActivity(
            User caller,
            Long taskId,
            int page,
            int size) {
        Task task = taskRepository.findWithDetailsById(taskId)
                .orElseThrow(() -> ApiException.notFound("Task with id " + taskId + " was not found"));

        if (caller.getRole() == UserRole.MANAGER
                && !task.getProject().getManager().getId().equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "You do not have permission to view activity for tasks in another manager's project");
        }
        if (caller.getRole() == UserRole.EMPLOYEE
                && !task.getAssignee().getId().equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Employees can only view activity for tasks assigned to them");
        }

        return listActivity(caller, null, taskId, null, null, page, size, "createdAt", "desc");
    }

    private void validateFilterAccess(User caller, Long projectId, Long taskId) {
        if (caller.getRole() == UserRole.EMPLOYEE) {
            if (projectId != null) {
                throw ApiException.forbidden("ACCESS_DENIED",
                        "Employees cannot access project-wide activity history");
            }
            if (taskId != null) {
                Long assigneeId = taskRepository.findAssigneeIdByTaskId(taskId)
                        .orElseThrow(() -> ApiException.notFound("Task with id " + taskId + " was not found"));
                if (!assigneeId.equals(caller.getId())) {
                    throw ApiException.forbidden("ACCESS_DENIED",
                            "Employees can only view activity for tasks assigned to them");
                }
            }
        } else if (caller.getRole() == UserRole.MANAGER) {
            if (projectId != null) {
                Project project = projectRepository.findWithManagerById(projectId)
                        .orElseThrow(() -> ApiException.notFound("Project with id " + projectId + " was not found"));
                if (!project.getManager().getId().equals(caller.getId())) {
                    throw ApiException.forbidden("ACCESS_DENIED",
                            "Managers can only view activity for projects they own");
                }
            }
            if (taskId != null) {
                taskRepository.findProjectManagerIdByTaskId(taskId).ifPresent(ownerId -> {
                    if (!ownerId.equals(caller.getId())) {
                        throw ApiException.forbidden("ACCESS_DENIED",
                                "Managers can only view activity for tasks in projects they own");
                    }
                });
            }
        }
    }
}
