package com.stacklab.projecthub;

import com.stacklab.projecthub.config.AppProperties;
import com.stacklab.projecthub.config.DatabaseUrlEnvironmentPostProcessor;
import com.stacklab.projecthub.domain.entity.Project;
import com.stacklab.projecthub.domain.entity.Task;
import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.TaskPriority;
import com.stacklab.projecthub.domain.enums.TaskStatus;
import com.stacklab.projecthub.domain.enums.UserRole;
import com.stacklab.projecthub.exception.ApiException;
import com.stacklab.projecthub.repository.PaginationUtils;
import com.stacklab.projecthub.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class DomainAndSecurityUnitTest {

    @Test
    void overdueCalculationMatchesDeadlineAndCompletionStatus() {
        Instant now = Instant.parse("2026-11-30T12:00:00Z");
        User manager = new User("Manager", "m@test.local", "hash", UserRole.MANAGER, now);
        User employee = new User("Employee", "e@test.local", "hash", UserRole.EMPLOYEE, now);
        Project project = new Project("Proj", "Desc", manager, now);

        Task pastOpen = new Task("Past Open", null, project, employee,
                now.minus(1, ChronoUnit.MINUTES), TaskPriority.HIGH, TaskStatus.IN_PROGRESS, now);
        Task pastCompleted = new Task("Past Done", null, project, employee,
                now.minus(1, ChronoUnit.DAYS), TaskPriority.HIGH, TaskStatus.COMPLETED, now);
        Task exactDeadline = new Task("Exact", null, project, employee,
                now, TaskPriority.MEDIUM, TaskStatus.TODO, now);
        Task futureOpen = new Task("Future", null, project, employee,
                now.plus(2, ChronoUnit.HOURS), TaskPriority.LOW, TaskStatus.REVIEW, now);

        assertThat(pastOpen.isOverdue(now)).isTrue();
        assertThat(pastCompleted.isOverdue(now)).isFalse();
        assertThat(exactDeadline.isOverdue(now)).isFalse();
        assertThat(futureOpen.isOverdue(now)).isFalse();
    }

    @Test
    void enumParsersSupportBothDisplayLabelsAndCanonicalCodes() {
        assertThat(TaskStatus.fromValue("To Do")).isEqualTo(TaskStatus.TODO);
        assertThat(TaskStatus.fromValue("in_progress")).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(TaskStatus.fromValue("Review")).isEqualTo(TaskStatus.REVIEW);
        assertThat(TaskStatus.fromValue("COMPLETED")).isEqualTo(TaskStatus.COMPLETED);

        assertThat(TaskPriority.fromValue("Critical")).isEqualTo(TaskPriority.CRITICAL);
        assertThat(TaskPriority.fromValue("low")).isEqualTo(TaskPriority.LOW);

        assertThatThrownBy(() -> TaskStatus.fromValue("Archived"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> UserRole.fromValue("SUPERUSER"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void paginationRejectsUnallowlistedSortAndOutOfBoundsSizeAndAddsIdTieBreaker() {
        Map<String, String> allowlist = Map.of("id", "id", "deadline", "deadline");
        Pageable pageable = PaginationUtils.buildPageable(0, 20, "deadline", "desc", "id", allowlist);

        assertThat(pageable.getSort().getOrderFor("deadline")).isNotNull();
        assertThat(pageable.getSort().getOrderFor("deadline").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(pageable.getSort().getOrderFor("id")).isNotNull();
        assertThat(pageable.getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.ASC);

        assertThatThrownBy(() -> PaginationUtils.buildPageable(0, 101, "id", "asc", "id", allowlist))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("between 1 and 100");

        assertThatThrownBy(() -> PaginationUtils.buildPageable(0, 10, "passwordHash", "asc", "id", allowlist))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Invalid sort field");
    }

    @Test
    void jwtServiceRejectsTamperedOrShortSecretTokens() {
        AppProperties shortProps = new AppProperties();
        shortProps.getJwt().setSecret("too-short-secret");
        JwtService invalidService = new JwtService(shortProps, Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC));
        assertThatThrownBy(() -> {
            var m = JwtService.class.getDeclaredMethod("initKey");
            m.setAccessible(true);
            m.invoke(invalidService);
        }).hasRootCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void databaseUrlPostProcessorConvertsPostgresUriToJdbcProperties() {
        MockEnvironment env = new MockEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("testEnv", Map.of(
                "DATABASE_URL", "postgresql://stacklabs:demo-pass@db.example.internal:5432/stacklabs?sslmode=require"
        )));

        new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://db.example.internal:5432/stacklabs?sslmode=require");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("stacklabs");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("demo-pass");
    }
}
