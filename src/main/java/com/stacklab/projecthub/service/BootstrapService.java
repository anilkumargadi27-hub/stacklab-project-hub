package com.stacklab.projecthub.service;

import com.stacklab.projecthub.config.AppProperties;
import com.stacklab.projecthub.domain.entity.Notification;
import com.stacklab.projecthub.domain.entity.Project;
import com.stacklab.projecthub.domain.entity.Task;
import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.*;
import com.stacklab.projecthub.repository.NotificationRepository;
import com.stacklab.projecthub.repository.ProjectRepository;
import com.stacklab.projecthub.repository.TaskRepository;
import com.stacklab.projecthub.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class BootstrapService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapService.class);

    private final AppProperties properties;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final NotificationRepository notificationRepository;
    private final ActivityLogService activityLogService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public BootstrapService(
            AppProperties properties,
            UserRepository userRepository,
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            NotificationRepository notificationRepository,
            ActivityLogService activityLogService,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.notificationRepository = notificationRepository;
        this.activityLogService = activityLogService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        bootstrapAdminIfConfigured();
        if (properties.getSeed().isDemo()) {
            seedDemoDataIfEmpty();
        }
    }

    private void bootstrapAdminIfConfigured() {
        String email = properties.getBootstrap().getAdmin().getEmail();
        String password = properties.getBootstrap().getAdmin().getPassword();
        String name = properties.getBootstrap().getAdmin().getName();

        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return;
        }
        String normalized = AuthService.normalizeEmail(email);
        if (password.length() < 8 || password.length() > 72) {
            throw new IllegalStateException(
                    "APP_BOOTSTRAP_ADMIN_PASSWORD must be between 8 and 72 characters");
        }
        if (userRepository.existsByEmailIgnoreCase(normalized)) {
            return;
        }

        String displayName = (name == null || name.isBlank()) ? "System Administrator" : name.trim();
        User admin = new User(
                displayName,
                normalized,
                passwordEncoder.encode(password),
                UserRole.ADMIN,
                clock.instant()
        );
        User saved = userRepository.save(admin);
        activityLogService.record(
                saved,
                null,
                null,
                ActivityEntityType.USER,
                saved.getId(),
                ActivityAction.USER_CREATED,
                "Bootstrapped administrator account: " + saved.getFullName(),
                "role=ADMIN"
        );
        log.info("Bootstrapped initial administrator user id={}", saved.getId());
    }

    private void seedDemoDataIfEmpty() {
        if (projectRepository.count() > 0) {
            return;
        }
        String demoPassword = properties.getSeed().getDemoPassword();
        if (demoPassword == null || demoPassword.isBlank() || demoPassword.length() < 8) {
            throw new IllegalStateException(
                    "APP_DEMO_USER_PASSWORD (>= 8 characters) must be configured when APP_SEED_DEMO=true");
        }

        Instant now = clock.instant();
        User manager = ensureUser("Maya Rao", "manager@stacklab.local", demoPassword, UserRole.MANAGER, now);
        User devOne = ensureUser("Aarav Mehta", "employee1@stacklab.local", demoPassword, UserRole.EMPLOYEE, now);
        User devTwo = ensureUser("Priya Nair", "employee2@stacklab.local", demoPassword, UserRole.EMPLOYEE, now);
        ensureUser("Kabir Verma", "employee3@stacklab.local", demoPassword, UserRole.EMPLOYEE, now);

        Project corePlatform = projectRepository.save(new Project(
                "Core API Modernization",
                "Migrate billing webhooks, tighten audit logs, and enforce optimistic concurrency across task edits.",
                manager,
                now
        ));
        Project mobilePortal = projectRepository.save(new Project(
                "Employee Self-Service Portal",
                "Streamline notification inbox and mobile task status updates.",
                manager,
                now
        ));

        Task overdueTask = taskRepository.save(new Task(
                "Audit webhook retry policy",
                "Verify idempotency keys and dead-letter alert thresholds before release.",
                corePlatform,
                devOne,
                now.minus(1, ChronoUnit.DAYS),
                TaskPriority.CRITICAL,
                TaskStatus.IN_PROGRESS,
                now
        ));
        Task upcomingTask = taskRepository.save(new Task(
                "Publish OpenAPI client contract",
                "Export OpenAPI schema and verify Swagger UI bearer flow.",
                corePlatform,
                devTwo,
                now.plus(3, ChronoUnit.DAYS),
                TaskPriority.HIGH,
                TaskStatus.REVIEW,
                now
        ));
        Task completedTask = taskRepository.save(new Task(
                "Configure Flyway UTC migrations",
                "Validate PostgreSQL constraints and partial overdue index.",
                mobilePortal,
                devOne,
                now.plus(2, ChronoUnit.DAYS),
                TaskPriority.MEDIUM,
                TaskStatus.COMPLETED,
                now.minus(4, ChronoUnit.HOURS)
        ));

        notificationRepository.save(new Notification(
                devOne,
                overdueTask.getId(),
                "New task assigned",
                manager.getFullName() + " assigned you '" + overdueTask.getTitle() + "' in Core API Modernization.",
                now
        ));
        notificationRepository.save(new Notification(
                devTwo,
                upcomingTask.getId(),
                "New task assigned",
                manager.getFullName() + " assigned you '" + upcomingTask.getTitle() + "' in Core API Modernization.",
                now
        ));

        activityLogService.record(manager, corePlatform.getId(), null, ActivityEntityType.PROJECT,
                corePlatform.getId(), ActivityAction.PROJECT_CREATED,
                "Created project '" + corePlatform.getName() + "'", "Demo workspace seeded");
        activityLogService.record(manager, corePlatform.getId(), overdueTask.getId(), ActivityEntityType.TASK,
                overdueTask.getId(), ActivityAction.TASK_CREATED,
                "Created task '" + overdueTask.getTitle() + "'", "Seeded open past-deadline task");
        activityLogService.record(devOne, mobilePortal.getId(), completedTask.getId(), ActivityEntityType.TASK,
                completedTask.getId(), ActivityAction.TASK_COMPLETED,
                "Completed task '" + completedTask.getTitle() + "'", "completedAt=" + completedTask.getCompletedAt());

        log.info("Seeded local demo projects and tasks because APP_SEED_DEMO=true");
    }

    private User ensureUser(String name, String email, String password, UserRole role, Instant now) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseGet(() -> userRepository.save(
                        new User(name, email, passwordEncoder.encode(password), role, now)
                ));
    }
}
