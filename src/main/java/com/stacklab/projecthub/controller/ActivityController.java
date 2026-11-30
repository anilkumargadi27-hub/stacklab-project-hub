package com.stacklab.projecthub.controller;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.ActivityAction;
import com.stacklab.projecthub.dto.activity.ActivityLogResponse;
import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.security.CurrentUserService;
import com.stacklab.projecthub.service.ActivityLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/activity")
@Tag(name = "Activity", description = "Authorized audit activity history across users, projects, and tasks")
public class ActivityController {

    private final ActivityLogService activityLogService;
    private final CurrentUserService currentUserService;

    public ActivityController(
            ActivityLogService activityLogService,
            CurrentUserService currentUserService) {
        this.activityLogService = activityLogService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Operation(summary = "List authorized activity logs with filtering and pagination")
    public ResponseEntity<PagedResponse<ActivityLogResponse>> listActivity(
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Long taskId,
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) ActivityAction action,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(
                activityLogService.listActivity(caller, projectId, taskId, actorId, action, page, size, sortBy, sortDir));
    }
}
