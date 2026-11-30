package com.stacklab.projecthub.controller;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.UserRole;
import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.dto.user.AssigneeSummary;
import com.stacklab.projecthub.dto.user.CreateUserRequest;
import com.stacklab.projecthub.dto.user.UpdateUserRequest;
import com.stacklab.projecthub.dto.user.UserResponse;
import com.stacklab.projecthub.security.CurrentUserService;
import com.stacklab.projecthub.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Users", description = "Admin user management and Manager/Admin assignee directory")
public class UserController {

    private final UserService userService;
    private final CurrentUserService currentUserService;

    public UserController(UserService userService, CurrentUserService currentUserService) {
        this.userService = userService;
        this.currentUserService = currentUserService;
    }

    @PostMapping
    @Operation(summary = "Create a user account with role assignment (Admin only)")
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        User admin = currentUserService.requireActiveUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createUser(admin, request));
    }

    @GetMapping
    @Operation(summary = "List users with pagination, sorting, and filters (Admin only)")
    public ResponseEntity<PagedResponse<UserResponse>> listUsers(
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        User admin = currentUserService.requireActiveUser();
        return ResponseEntity.ok(userService.listUsers(admin, role, active, search, page, size, sortBy, sortDir));
    }

    @GetMapping("/assignees")
    @Operation(summary = "List active users eligible for task assignment (Admin or Manager)")
    public ResponseEntity<List<AssigneeSummary>> listAssignees() {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(userService.listActiveAssignees(caller));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a user by ID (Admin only)")
    public ResponseEntity<UserResponse> getUser(@PathVariable Long id) {
        User admin = currentUserService.requireActiveUser();
        return ResponseEntity.ok(userService.getUser(admin, id));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Update user details, role, or activation status (Admin only)")
    public ResponseEntity<UserResponse> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRequest request) {
        User admin = currentUserService.requireActiveUser();
        return ResponseEntity.ok(userService.updateUser(admin, id, request));
    }
}
