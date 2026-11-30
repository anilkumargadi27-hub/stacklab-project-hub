package com.stacklab.projecthub.service;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.ActivityAction;
import com.stacklab.projecthub.domain.enums.ActivityEntityType;
import com.stacklab.projecthub.domain.enums.UserRole;
import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.dto.user.AssigneeSummary;
import com.stacklab.projecthub.dto.user.CreateUserRequest;
import com.stacklab.projecthub.dto.user.UpdateUserRequest;
import com.stacklab.projecthub.dto.user.UserResponse;
import com.stacklab.projecthub.exception.ApiException;
import com.stacklab.projecthub.repository.PaginationUtils;
import com.stacklab.projecthub.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class UserService {

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "id", "id",
            "fullName", "fullName",
            "email", "email",
            "role", "role",
            "createdAt", "createdAt"
    );

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ActivityLogService activityLogService;
    private final Clock clock;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            ActivityLogService activityLogService,
            Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.activityLogService = activityLogService;
        this.clock = clock;
    }

    @Transactional
    public UserResponse createUser(User admin, CreateUserRequest request) {
        requireAdmin(admin);
        String email = AuthService.normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("DUPLICATE_EMAIL", "An account with this email already exists");
        }

        Instant now = clock.instant();
        User user = new User(
                request.fullName().trim(),
                email,
                passwordEncoder.encode(request.password()),
                request.role(),
                now
        );
        if (request.active() != null) {
            user.setActive(request.active());
        }
        User saved = userRepository.save(user);

        activityLogService.record(
                admin,
                null,
                null,
                ActivityEntityType.USER,
                saved.getId(),
                ActivityAction.USER_CREATED,
                "Created user " + saved.getFullName() + " (" + saved.getRole().name() + ")",
                "email=" + saved.getEmail() + ", active=" + saved.isActive()
        );
        return UserResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PagedResponse<UserResponse> listUsers(
            User admin,
            UserRole role,
            Boolean active,
            String search,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        requireAdmin(admin);

        String resolvedSortBy = (sortBy == null || sortBy.isBlank()) ? "id" : sortBy.trim();
        String resolvedSortDir = (sortDir == null || sortDir.isBlank()) ? "asc" : sortDir.trim().toLowerCase();
        Pageable pageable = PaginationUtils.buildPageable(
                page, size, resolvedSortBy, resolvedSortDir, "id", SORT_FIELDS);

        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<UserResponse> result = userRepository.findAll(spec, pageable).map(UserResponse::from);
        return PaginationUtils.toPagedResponse(result, resolvedSortBy, resolvedSortDir);
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(User admin, Long userId) {
        requireAdmin(admin);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User with id " + userId + " was not found"));
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateUser(User admin, Long userId, UpdateUserRequest request) {
        requireAdmin(admin);
        User target = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User with id " + userId + " was not found"));

        if (request.fullName() == null && request.role() == null
                && request.active() == null && request.password() == null) {
            throw ApiException.badRequest("EMPTY_UPDATE", "At least one field must be provided to update a user");
        }

        if (Boolean.FALSE.equals(request.active()) && admin.getId().equals(target.getId())) {
            throw ApiException.badRequest("SELF_DEACTIVATION_BLOCKED",
                    "Administrators cannot deactivate their own active account");
        }

        List<String> changes = new ArrayList<>();
        boolean wasActive = target.isActive();

        if (request.fullName() != null) {
            String trimmed = request.fullName().trim();
            if (trimmed.length() < 2) {
                throw ApiException.badRequest("VALIDATION_FAILED", "Full name must be at least 2 characters");
            }
            if (!trimmed.equals(target.getFullName())) {
                changes.add("fullName updated");
                target.setFullName(trimmed);
            }
        }
        if (request.role() != null && request.role() != target.getRole()) {
            changes.add("role: " + target.getRole().name() + " -> " + request.role().name());
            target.setRole(request.role());
        }
        if (request.active() != null && request.active() != target.isActive()) {
            changes.add("active: " + target.isActive() + " -> " + request.active());
            target.setActive(request.active());
        }
        if (request.password() != null) {
            if (request.password().isBlank()) {
                throw ApiException.badRequest("VALIDATION_FAILED", "Password cannot be blank");
            }
            changes.add("password rotated");
            target.setPasswordHash(passwordEncoder.encode(request.password()));
        }

        target.setUpdatedAt(clock.instant());
        User saved = userRepository.save(target);

        ActivityAction action = ActivityAction.USER_UPDATED;
        if (wasActive && !saved.isActive()) {
            action = ActivityAction.USER_DEACTIVATED;
        } else if (!wasActive && saved.isActive()) {
            action = ActivityAction.USER_REACTIVATED;
        }

        if (!changes.isEmpty()) {
            activityLogService.record(
                    admin,
                    null,
                    null,
                    ActivityEntityType.USER,
                    saved.getId(),
                    action,
                    "Updated user " + saved.getFullName(),
                    String.join("; ", changes)
            );
        }

        return UserResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<AssigneeSummary> listActiveAssignees(User caller) {
        if (caller.getRole() != UserRole.ADMIN && caller.getRole() != UserRole.MANAGER) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "Only Admins and Managers can list assignable users");
        }
        return userRepository.findByActiveTrueOrderByFullNameAscIdAsc().stream()
                .map(AssigneeSummary::from)
                .toList();
    }

    private static void requireAdmin(User caller) {
        if (caller.getRole() != UserRole.ADMIN) {
            throw ApiException.forbidden("ACCESS_DENIED", "Administrator role is required");
        }
    }
}
