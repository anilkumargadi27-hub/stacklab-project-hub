package com.stacklab.projecthub.controller;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.TaskPriority;
import com.stacklab.projecthub.domain.enums.TaskStatus;
import com.stacklab.projecthub.dto.activity.ActivityLogResponse;
import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.dto.task.CreateTaskRequest;
import com.stacklab.projecthub.dto.task.TaskResponse;
import com.stacklab.projecthub.dto.task.UpdateTaskRequest;
import com.stacklab.projecthub.security.CurrentUserService;
import com.stacklab.projecthub.service.ActivityLogService;
import com.stacklab.projecthub.service.TaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tasks")
@Tag(name = "Tasks", description = "Task lifecycle, filtering, optimistic locking, and task activity history")
public class TaskController {

    private final TaskService taskService;
    private final ActivityLogService activityLogService;
    private final CurrentUserService currentUserService;

    public TaskController(
            TaskService taskService,
            ActivityLogService activityLogService,
            CurrentUserService currentUserService) {
        this.taskService = taskService;
        this.activityLogService = activityLogService;
        this.currentUserService = currentUserService;
    }

    @PostMapping
    @Operation(summary = "Create and assign a task (Admin or owning Manager)")
    public ResponseEntity<TaskResponse> createTask(@Valid @RequestBody CreateTaskRequest request) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(taskService.createTask(caller, request));
    }

    @GetMapping
    @Operation(summary = "List authorized tasks with pagination, sorting, and filters")
    public ResponseEntity<PagedResponse<TaskResponse>> listTasks(
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(taskService.listTasks(
                caller, projectId, assigneeId, status, priority, overdue, search, page, size, sortBy, sortDir));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a task by ID including current optimistic lock version")
    public ResponseEntity<TaskResponse> getTask(@PathVariable Long id) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(taskService.getTask(caller, id));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Update a task with required optimistic locking version")
    public ResponseEntity<TaskResponse> updateTask(
            @PathVariable Long id,
            @Valid @RequestBody UpdateTaskRequest request) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(taskService.updateTask(caller, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a task with required optimistic locking version (Admin or owning Manager)")
    public ResponseEntity<Void> deleteTask(
            @PathVariable Long id,
            @RequestParam Long version) {
        User caller = currentUserService.requireActiveUser();
        taskService.deleteTask(caller, id, version);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/activity")
    @Operation(summary = "Get authorized audit activity history for a specific task")
    public ResponseEntity<PagedResponse<ActivityLogResponse>> getTaskActivity(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(activityLogService.listTaskActivity(caller, id, page, size));
    }
}
