package com.stacklab.projecthub.service;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.ActivityAction;
import com.stacklab.projecthub.domain.enums.ActivityEntityType;
import com.stacklab.projecthub.domain.enums.UserRole;
import com.stacklab.projecthub.dto.auth.AuthResponse;
import com.stacklab.projecthub.dto.auth.LoginRequest;
import com.stacklab.projecthub.dto.auth.RegisterRequest;
import com.stacklab.projecthub.dto.user.UserResponse;
import com.stacklab.projecthub.exception.ApiException;
import com.stacklab.projecthub.repository.UserRepository;
import com.stacklab.projecthub.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ActivityLogService activityLogService;
    private final Clock clock;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            ActivityLogService activityLogService,
            Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.activityLogService = activityLogService;
        this.clock = clock;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request.role() != null && !request.role().isBlank()) {
            UserRole requestedRole;
            try {
                requestedRole = UserRole.fromValue(request.role());
            } catch (IllegalArgumentException ex) {
                throw ApiException.badRequest("INVALID_ROLE", ex.getMessage());
            }
            if (requestedRole != UserRole.EMPLOYEE) {
                throw ApiException.forbidden(
                        "ROLE_ESCALATION_BLOCKED",
                        "Public registration creates EMPLOYEE accounts only; privileged roles cannot be self-assigned"
                );
            }
        }

        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw ApiException.conflict("DUPLICATE_EMAIL", "An account with this email already exists");
        }

        User user = new User(
                request.fullName().trim(),
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                UserRole.EMPLOYEE,
                clock.instant()
        );
        User saved = userRepository.save(user);

        activityLogService.record(
                saved,
                null,
                null,
                ActivityEntityType.USER,
                saved.getId(),
                ActivityAction.USER_REGISTERED,
                "Employee registered: " + saved.getFullName(),
                "role=EMPLOYEE"
        );

        String token = jwtService.generateToken(saved);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), UserResponse.from(saved));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> ApiException.unauthorized("INVALID_CREDENTIALS", "Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("INVALID_CREDENTIALS", "Invalid email or password");
        }

        if (!user.isActive()) {
            throw ApiException.unauthorized("ACCOUNT_DEACTIVATED", "This account has been deactivated");
        }

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), UserResponse.from(user));
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
