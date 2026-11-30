package com.stacklab.projecthub.service;

import com.stacklab.projecthub.domain.entity.Project;
import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.ActivityAction;
import com.stacklab.projecthub.domain.enums.ActivityEntityType;
import com.stacklab.projecthub.domain.enums.UserRole;
import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.dto.project.CreateProjectRequest;
import com.stacklab.projecthub.dto.project.ProjectResponse;
import com.stacklab.projecthub.dto.project.UpdateProjectRequest;
import com.stacklab.projecthub.exception.ApiException;
import com.stacklab.projecthub.repository.PaginationUtils;
import com.stacklab.projecthub.repository.ProjectRepository;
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

@Service
public class ProjectService {

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "id", "id",
            "name", "name",
            "archived", "archived",
            "createdAt", "createdAt",
            "updatedAt", "updatedAt"
    );

    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ActivityLogService activityLogService;
    private final Clock clock;

    public ProjectService(
            ProjectRepository projectRepository,
            UserRepository userRepository,
            ActivityLogService activityLogService,
            Clock clock) {
        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
        this.activityLogService = activityLogService;
        this.clock = clock;
    }

    @Transactional
    public ProjectResponse createProject(User caller, CreateProjectRequest request) {
        requireAdminOrManager(caller);

        User manager;
        if (caller.getRole() == UserRole.MANAGER) {
            if (request.managerId() != null && !request.managerId().equals(caller.getId())) {
                throw ApiException.forbidden("ACCESS_DENIED",
                        "Managers can only create projects owned by themselves");
            }
            manager = caller;
        } else {
            Long targetManagerId = request.managerId() != null ? request.managerId() : caller.getId();
            manager = resolveEligibleManager(targetManagerId);
        }

        Instant now = clock.instant();
        String description = request.description() != null ? request.description().trim() : null;
        Project project = new Project(request.name().trim(), description, manager, now);
        Project saved = projectRepository.save(project);

        activityLogService.record(
                caller,
                saved.getId(),
                null,
                ActivityEntityType.PROJECT,
                saved.getId(),
                ActivityAction.PROJECT_CREATED,
                "Created project '" + saved.getName() + "'",
                "manager=" + manager.getFullName() + " (#" + manager.getId() + ")"
        );
        return ProjectResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProjectResponse> listProjects(
            User caller,
            Long managerId,
            Boolean archived,
            String search,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        requireAdminOrManager(caller);

        if (caller.getRole() == UserRole.MANAGER && managerId != null && !managerId.equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Managers cannot list projects belonging to another manager");
        }

        String resolvedSortBy = (sortBy == null || sortBy.isBlank()) ? "id" : sortBy.trim();
        String resolvedSortDir = (sortDir == null || sortDir.isBlank()) ? "asc" : sortDir.trim().toLowerCase();
        Pageable pageable = PaginationUtils.buildPageable(
                page, size, resolvedSortBy, resolvedSortDir, "id", SORT_FIELDS);

        Long scopedManagerId = caller.getRole() == UserRole.MANAGER ? caller.getId() : managerId;

        Specification<Project> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (scopedManagerId != null) {
                predicates.add(cb.equal(root.get("manager").get("id"), scopedManagerId));
            }
            if (archived != null) {
                predicates.add(cb.equal(root.get("archived"), archived));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<ProjectResponse> result = projectRepository.findAll(spec, pageable).map(ProjectResponse::from);
        return PaginationUtils.toPagedResponse(result, resolvedSortBy, resolvedSortDir);
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(User caller, Long projectId) {
        requireAdminOrManager(caller);
        Project project = projectRepository.findWithManagerById(projectId)
                .orElseThrow(() -> ApiException.notFound("Project with id " + projectId + " was not found"));

        if (caller.getRole() == UserRole.MANAGER && !project.getManager().getId().equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Managers can only view projects they own");
        }
        return ProjectResponse.from(project);
    }

    @Transactional
    public ProjectResponse updateProject(User caller, Long projectId, UpdateProjectRequest request) {
        requireAdminOrManager(caller);
        Project project = projectRepository.findWithManagerById(projectId)
                .orElseThrow(() -> ApiException.notFound("Project with id " + projectId + " was not found"));

        if (caller.getRole() == UserRole.MANAGER && !project.getManager().getId().equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Managers can only update projects they own");
        }

        if (request.name() == null && request.description() == null
                && request.managerId() == null && request.archived() == null) {
            throw ApiException.badRequest("EMPTY_UPDATE", "At least one field must be provided to update a project");
        }

        boolean unarchiving = project.isArchived() && Boolean.FALSE.equals(request.archived());
        if (project.isArchived() && !unarchiving && (request.name() != null
                || request.description() != null || request.managerId() != null)) {
            throw ApiException.conflict("ARCHIVED_PROJECT",
                    "Archived projects are read-only; unarchive the project before editing fields");
        }

        if (request.managerId() != null && !request.managerId().equals(project.getManager().getId())) {
            if (caller.getRole() != UserRole.ADMIN) {
                throw ApiException.forbidden("ACCESS_DENIED",
                        "Only an Administrator can assign or change a project's manager");
            }
            User newManager = resolveEligibleManager(request.managerId());
            String oldManagerName = project.getManager().getFullName();
            project.setManager(newManager);
            activityLogService.record(
                    caller,
                    project.getId(),
                    null,
                    ActivityEntityType.PROJECT,
                    project.getId(),
                    ActivityAction.PROJECT_MANAGER_CHANGED,
                    "Changed manager of project '" + project.getName() + "'",
                    oldManagerName + " -> " + newManager.getFullName()
            );
        }

        boolean fieldUpdated = false;
        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.length() < 2) {
                throw ApiException.badRequest("VALIDATION_FAILED", "Project name must be at least 2 characters");
            }
            if (!trimmed.equals(project.getName())) {
                project.setName(trimmed);
                fieldUpdated = true;
            }
        }
        if (request.description() != null) {
            String trimmedDesc = request.description().trim();
            if (!trimmedDesc.equals(project.getDescription())) {
                project.setDescription(trimmedDesc);
                fieldUpdated = true;
            }
        }

        if (fieldUpdated) {
            activityLogService.record(
                    caller,
                    project.getId(),
                    null,
                    ActivityEntityType.PROJECT,
                    project.getId(),
                    ActivityAction.PROJECT_UPDATED,
                    "Updated project '" + project.getName() + "'",
                    "Project metadata updated"
            );
        }

        if (request.archived() != null && request.archived() != project.isArchived()) {
            project.setArchived(request.archived());
            activityLogService.record(
                    caller,
                    project.getId(),
                    null,
                    ActivityEntityType.PROJECT,
                    project.getId(),
                    request.archived() ? ActivityAction.PROJECT_ARCHIVED : ActivityAction.PROJECT_UNARCHIVED,
                    (request.archived() ? "Archived" : "Unarchived") + " project '" + project.getName() + "'",
                    "archived=" + request.archived()
            );
        }

        project.setUpdatedAt(clock.instant());
        Project saved = projectRepository.save(project);
        return ProjectResponse.from(saved);
    }

    private User resolveEligibleManager(Long managerId) {
        User user = userRepository.findById(managerId)
                .orElseThrow(() -> ApiException.notFound("Manager user with id " + managerId + " was not found"));
        if (!user.isActive()) {
            throw ApiException.badRequest("INACTIVE_MANAGER", "Cannot assign an inactive user as project manager");
        }
        if (user.getRole() != UserRole.MANAGER && user.getRole() != UserRole.ADMIN) {
            throw ApiException.badRequest("INVALID_PROJECT_MANAGER",
                    "Project manager must have the MANAGER or ADMIN role");
        }
        return user;
    }

    private static void requireAdminOrManager(User caller) {
        if (caller.getRole() != UserRole.ADMIN && caller.getRole() != UserRole.MANAGER) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Only Admins and Managers can manage projects");
        }
    }
}
