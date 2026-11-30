package com.stacklab.projecthub;

import com.fasterxml.jackson.databind.JsonNode;
import com.stacklab.projecthub.domain.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowAndAnalyticsIntegrationTest extends AbstractIntegrationTest {

    @Test
    void notificationsOverdueCompletionReopenAndPaginationBehaveDeterministically() {
        String adminToken = seedAdminAndLogin("admin@example.test", "admin-pass-1");
        String managerToken = createUserAndLogin(adminToken, "Manager", "mgr@example.test", "mgr-pass-1", UserRole.MANAGER);
        String emp1Token = createUserAndLogin(adminToken, "Emp One", "e1@example.test", "emp-pass-1", UserRole.EMPLOYEE);
        String emp2Token = createUserAndLogin(adminToken, "Emp Two", "e2@example.test", "emp-pass-2", UserRole.EMPLOYEE);

        Long emp1Id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e1@example.test'", Long.class);
        Long emp2Id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e2@example.test'", Long.class);

        long projectId = exchangeJson(
                "/api/projects",
                HttpMethod.POST,
                Map.of("name", "Release Pipeline"),
                managerToken
        ).getBody().get("id").asLong();

        // Create overdue task assigned to Emp 1
        String pastDeadline = Instant.now().minus(3, ChronoUnit.HOURS).toString();
        ResponseEntity<JsonNode> task1Res = exchangeJson(
                "/api/tasks",
                HttpMethod.POST,
                Map.of(
                        "title", "Overdue Security Audit",
                        "projectId", projectId,
                        "assigneeId", emp1Id,
                        "deadline", pastDeadline,
                        "priority", "Critical"
                ),
                managerToken
        );
        long task1Id = task1Res.getBody().get("id").asLong();
        assertThat(task1Res.getBody().get("overdue").asBoolean()).isTrue();

        // Emp 1 receives 1 notification; Emp 2 cannot mark Emp 1's notification read
        ResponseEntity<JsonNode> emp1Inbox = exchangeJson("/api/notifications", HttpMethod.GET, null, emp1Token);
        assertThat(emp1Inbox.getBody().get("unreadCount").asLong()).isEqualTo(1L);
        long notifId = emp1Inbox.getBody().get("notifications").get("items").get(0).get("id").asLong();

        assertThat(exchangeJson("/api/notifications/" + notifId + "/read", HttpMethod.PATCH, null, emp2Token).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<JsonNode> markedRead = exchangeJson(
                "/api/notifications/" + notifId + "/read", HttpMethod.PATCH, null, emp1Token);
        assertThat(markedRead.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(markedRead.getBody().get("read").asBoolean()).isTrue();

        // Unrelated edit does NOT create duplicate assignment notification
        ResponseEntity<JsonNode> unrelatedEdit = exchangeJson(
                "/api/tasks/" + task1Id,
                HttpMethod.PATCH,
                Map.of("version", 1, "priority", "High"),
                managerToken
        );
        assertThat(unrelatedEdit.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(exchangeJson("/api/notifications", HttpMethod.GET, null, emp1Token)
                .getBody().get("notifications").get("totalElements").asLong()).isEqualTo(1L);

        // Overdue filter includes task1 before completion
        ResponseEntity<JsonNode> overdueList = exchangeJson(
                "/api/tasks?overdue=true&sortBy=deadline&sortDir=asc", HttpMethod.GET, null, managerToken);
        assertThat(overdueList.getBody().get("items")).hasSize(1);

        // Completing task records completedAt and flips overdue=false
        ResponseEntity<JsonNode> completed = exchangeJson(
                "/api/tasks/" + task1Id,
                HttpMethod.PATCH,
                Map.of("version", 2, "status", "Completed"),
                emp1Token
        );
        assertThat(completed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(completed.getBody().get("overdue").asBoolean()).isFalse();
        String firstCompletedAt = completed.getBody().get("completedAt").asText();
        assertThat(firstCompletedAt).isNotBlank();

        // Saving an already completed task preserves original completedAt and emits no duplicate TASK_COMPLETED
        ResponseEntity<JsonNode> savedAgain = exchangeJson(
                "/api/tasks/" + task1Id,
                HttpMethod.PATCH,
                Map.of("version", 3, "title", "Overdue Security Audit (Verified)", "status", "Completed"),
                managerToken
        );
        assertThat(savedAgain.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(savedAgain.getBody().get("completedAt").asText()).isEqualTo(firstCompletedAt);
        long completedEvents = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_logs WHERE task_id = ? AND action = 'TASK_COMPLETED'",
                Long.class, task1Id);
        assertThat(completedEvents).isEqualTo(1L);

        // Reopening clears completedAt and logs TASK_REOPENED while preserving historical TASK_COMPLETED
        ResponseEntity<JsonNode> reopened = exchangeJson(
                "/api/tasks/" + task1Id,
                HttpMethod.PATCH,
                Map.of("version", 4, "status", "In Progress"),
                emp1Token
        );
        assertThat(reopened.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(reopened.getBody().get("completedAt").isNull()).isTrue();
        assertThat(reopened.getBody().get("overdue").asBoolean()).isTrue();
        long reopenedEvents = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_logs WHERE task_id = ? AND action = 'TASK_REOPENED'",
                Long.class, task1Id);
        assertThat(reopenedEvents).isEqualTo(1L);

        // Reassigning creates notification for new assignee (Emp 2)
        ResponseEntity<JsonNode> reassigned = exchangeJson(
                "/api/tasks/" + task1Id,
                HttpMethod.PATCH,
                Map.of("version", 5, "assigneeId", emp2Id),
                managerToken
        );
        assertThat(reassigned.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(exchangeJson("/api/notifications", HttpMethod.GET, null, emp2Token)
                .getBody().get("unreadCount").asLong()).isEqualTo(1L);
    }

    @Test
    void analyticsComputesRealDatabaseAggregationsScopedByRoleIncludingZeroTaskEmployees() {
        String adminToken = seedAdminAndLogin("admin@example.test", "admin-pass-1");
        String mgr1Token = createUserAndLogin(adminToken, "Manager 1", "m1@example.test", "mgr-pass-1", UserRole.MANAGER);
        String mgr2Token = createUserAndLogin(adminToken, "Manager 2", "m2@example.test", "mgr-pass-2", UserRole.MANAGER);
        String emp1Token = createUserAndLogin(adminToken, "Emp Active", "e1@example.test", "emp-pass-1", UserRole.EMPLOYEE);
        createUserAndLogin(adminToken, "Emp Zero Tasks", "e0@example.test", "emp-pass-0", UserRole.EMPLOYEE);

        Long emp1Id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e1@example.test'", Long.class);

        long p1 = exchangeJson("/api/projects", HttpMethod.POST, Map.of("name", "M1 Project"), mgr1Token)
                .getBody().get("id").asLong();
        long p2 = exchangeJson("/api/projects", HttpMethod.POST, Map.of("name", "M2 Project"), mgr2Token)
                .getBody().get("id").asLong();

        // Manager 1 creates 2 tasks for Emp 1: 1 Completed, 1 Overdue To Do
        exchangeJson("/api/tasks", HttpMethod.POST, Map.of(
                "title", "Task Done",
                "projectId", p1,
                "assigneeId", emp1Id,
                "deadline", Instant.now().plus(2, ChronoUnit.DAYS).toString(),
                "priority", "Medium",
                "status", "Completed"
        ), mgr1Token);
        exchangeJson("/api/tasks", HttpMethod.POST, Map.of(
                "title", "Task Overdue",
                "projectId", p1,
                "assigneeId", emp1Id,
                "deadline", Instant.now().minus(2, ChronoUnit.HOURS).toString(),
                "priority", "High",
                "status", "To Do"
        ), mgr1Token);

        // Manager 2 creates 1 task in M2 Project (must NOT appear in Manager 1's analytics!)
        exchangeJson("/api/tasks", HttpMethod.POST, Map.of(
                "title", "Other Manager Task",
                "projectId", p2,
                "assigneeId", emp1Id,
                "deadline", Instant.now().plus(5, ChronoUnit.DAYS).toString(),
                "priority", "Critical"
        ), mgr2Token);

        // Employee cannot access analytics
        assertThat(exchangeJson("/api/analytics/overview", HttpMethod.GET, null, emp1Token).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        // Manager 1 sees ONLY M1 Project data (1 project, 2 tasks, 1 completed, 1 pending, 1 overdue, Emp 1 = 50.0%, Emp Zero = 0.0%)
        ResponseEntity<JsonNode> mgr1Analytics = exchangeJson("/api/analytics/overview", HttpMethod.GET, null, mgr1Token);
        assertThat(mgr1Analytics.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode m1Body = mgr1Analytics.getBody();
        assertThat(m1Body.get("scope").asText()).isEqualTo("MANAGER_OWNED_PROJECTS");
        assertThat(m1Body.get("totalProjects").asLong()).isEqualTo(1L);
        assertThat(m1Body.get("totalTasks").asLong()).isEqualTo(2L);
        assertThat(m1Body.get("completedTasks").asLong()).isEqualTo(1L);
        assertThat(m1Body.get("pendingTasks").asLong()).isEqualTo(1L);
        assertThat(m1Body.get("overdueTasks").asLong()).isEqualTo(1L);
        assertThat(m1Body.get("employeePerformance")).hasSize(2);
        assertThat(m1Body.get("employeePerformance").get(0).get("completionPercentage").asDouble()).isEqualTo(50.0);
        assertThat(m1Body.get("employeePerformance").get(1).get("assignedCount").asLong()).isEqualTo(0L);
        assertThat(m1Body.get("employeePerformance").get(1).get("completionPercentage").asDouble()).isEqualTo(0.0);

        // Admin sees organization totals across both managers (2 projects, 3 tasks)
        ResponseEntity<JsonNode> adminAnalytics = exchangeJson("/api/analytics/overview", HttpMethod.GET, null, adminToken);
        assertThat(adminAnalytics.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(adminAnalytics.getBody().get("totalProjects").asLong()).isEqualTo(2L);
        assertThat(adminAnalytics.getBody().get("totalTasks").asLong()).isEqualTo(3L);
        assertThat(adminAnalytics.getBody().get("employeePerformance").get(0).get("completionPercentage").asDouble())
                .isEqualTo(33.3);
    }

    @Test
    void paginationAndSortingAreBoundedAllowlistedAndDeterministic() {
        String adminToken = seedAdminAndLogin("admin@example.test", "admin-pass-1");
        String managerToken = createUserAndLogin(adminToken, "Manager", "mgr@example.test", "mgr-pass-1", UserRole.MANAGER);
        createUserAndLogin(adminToken, "Emp", "e1@example.test", "emp-pass-1", UserRole.EMPLOYEE);
        Long empId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e1@example.test'", Long.class);

        long projectId = exchangeJson("/api/projects", HttpMethod.POST, Map.of("name", "Paging Project"), managerToken)
                .getBody().get("id").asLong();

        String sameDeadline = Instant.now().plus(2, ChronoUnit.DAYS).toString();
        for (int i = 1; i <= 5; i++) {
            exchangeJson("/api/tasks", HttpMethod.POST, Map.of(
                    "title", "Task " + i,
                    "projectId", projectId,
                    "assigneeId", empId,
                    "deadline", sameDeadline,
                    "priority", "Medium"
            ), managerToken);
        }

        ResponseEntity<JsonNode> page0 = exchangeJson(
                "/api/tasks?page=0&size=2&sortBy=deadline&sortDir=asc", HttpMethod.GET, null, managerToken);
        ResponseEntity<JsonNode> page1 = exchangeJson(
                "/api/tasks?page=1&size=2&sortBy=deadline&sortDir=asc", HttpMethod.GET, null, managerToken);

        assertThat(page0.getBody().get("totalElements").asLong()).isEqualTo(5L);
        assertThat(page0.getBody().get("items")).hasSize(2);
        assertThat(page1.getBody().get("items")).hasSize(2);
        assertThat(page0.getBody().get("items").get(1).get("id").asLong())
                .isLessThan(page1.getBody().get("items").get(0).get("id").asLong());

        assertThat(exchangeJson("/api/tasks?size=101", HttpMethod.GET, null, managerToken).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(exchangeJson("/api/tasks?sortBy=passwordHash", HttpMethod.GET, null, managerToken).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
