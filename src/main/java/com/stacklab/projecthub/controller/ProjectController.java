package com.stacklab.projecthub.controller;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.dto.project.CreateProjectRequest;
import com.stacklab.projecthub.dto.project.ProjectResponse;
import com.stacklab.projecthub.dto.project.UpdateProjectRequest;
import com.stacklab.projecthub.security.CurrentUserService;
import com.stacklab.projecthub.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects")
@Tag(name = "Projects", description = "Project creation, ownership, updates, and archiving")
public class ProjectController {

    private final ProjectService projectService;
    private final CurrentUserService currentUserService;

    public ProjectController(ProjectService projectService, CurrentUserService currentUserService) {
        this.projectService = projectService;
        this.currentUserService = currentUserService;
    }

    @PostMapping
    @Operation(summary = "Create a new project (Admin or Manager)")
    public ResponseEntity<ProjectResponse> createProject(@Valid @RequestBody CreateProjectRequest request) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.createProject(caller, request));
    }

    @GetMapping
    @Operation(summary = "List authorized projects with pagination and filtering (Admin or Manager)")
    public ResponseEntity<PagedResponse<ProjectResponse>> listProjects(
            @RequestParam(required = false) Long managerId,
            @RequestParam(required = false) Boolean archived,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(
                projectService.listProjects(caller, managerId, archived, search, page, size, sortBy, sortDir));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single project by ID (Admin or owning Manager)")
    public ResponseEntity<ProjectResponse> getProject(@PathVariable Long id) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(projectService.getProject(caller, id));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Update, reassign manager (Admin), or archive/unarchive a project")
    public ResponseEntity<ProjectResponse> updateProject(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProjectRequest request) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(projectService.updateProject(caller, id, request));
    }
}
