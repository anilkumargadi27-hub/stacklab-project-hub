package com.stacklab.projecthub.controller;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.dto.auth.AuthResponse;
import com.stacklab.projecthub.dto.auth.LoginRequest;
import com.stacklab.projecthub.dto.auth.RegisterRequest;
import com.stacklab.projecthub.dto.user.UserResponse;
import com.stacklab.projecthub.security.CurrentUserService;
import com.stacklab.projecthub.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Registration, JWT login, and current user identity")
public class AuthController {

    private final AuthService authService;
    private final CurrentUserService currentUserService;

    public AuthController(AuthService authService, CurrentUserService currentUserService) {
        this.authService = authService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/register")
    @SecurityRequirements
    @Operation(summary = "Publicly register a new Employee account")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Authenticate with email and password to receive a JWT")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the currently authenticated user profile")
    public ResponseEntity<UserResponse> me() {
        User current = currentUserService.requireActiveUser();
        return ResponseEntity.ok(UserResponse.from(current));
    }
}
