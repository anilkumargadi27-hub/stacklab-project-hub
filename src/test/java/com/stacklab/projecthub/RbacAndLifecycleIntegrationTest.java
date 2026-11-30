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

class RbacAndLifecycleIntegrationTest extends AbstractIntegrationTest {

    @Test
    void enforcesRoleBoundariesAcrossUsersProjectsAndTasksIncludingDirectRecordAccess() {
        String adminToken = seedAdminAndLogin("admin@example.test", "admin-pass-1");
        String managerAToken = createUserAndLogin(adminToken, "Manager A", "m1@example.test", "mgr-pass-1", UserRole.MANAGER);
        String managerBToken = createUserAndLogin(adminToken, "Manager B", "m2@example.test", "mgr-pass-2", UserRole.MANAGER);
        String emp1Token = createUserAndLogin(adminToken, "Employee 1", "e1@example.test", "emp-pass-1", UserRole.EMPLOYEE);
        String emp2Token = createUserAndLogin(adminToken, "Employee 2", "e2@example.test", "emp-pass-2", UserRole.EMPLOYEE);

        Long emp1Id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e1@example.test'", Long.class);
        Long emp2Id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e2@example.test'", Long.class);

        assertThat(exchangeJson("/api/users", HttpMethod.GET, null, managerAToken).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchangeJson("/api/users", HttpMethod.GET, null, emp1Token).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<JsonNode> projectRes = exchangeJson(
                "/api/projects",
                HttpMethod.POST,
                Map.of("name", "Alpha Project", "description", "Owned by Manager A"),
                managerAToken
        );
        assertThat(projectRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long projectId = projectRes.getBody().get("id").asLong();

        // Manager B cannot see Manager A's project in list or direct GET
        ResponseEntity<JsonNode> managerBList = exchangeJson("/api/projects", HttpMethod.GET, null, managerBToken);
        assertThat(managerBList.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(managerBList.getBody().get("items")).isEmpty();

        assertThat(exchangeJson("/api/projects/" + projectId, HttpMethod.GET, null, managerBToken).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchangeJson("/api/projects", HttpMethod.GET, null, emp1Token).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        // Manager A assigns a task to Employee 1
        String deadline = Instant.now().plus(2, ChronoUnit.DAYS).toString();
        ResponseEntity<JsonNode> taskRes = exchangeJson(
                "/api/tasks",
                HttpMethod.POST,
                Map.of(
                        "title", "Implement API Rate Limit",
                        "description", "Protect auth endpoints",
                        "projectId", projectId,
                        "assigneeId", emp1Id,
                        "deadline", deadline,
                        "priority", "High"
                ),
                managerAToken
        );
        assertThat(taskRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long taskId = taskRes.getBody().get("id").asLong();

        // Manager B cannot read or modify task in Manager A's project
        assertThat(exchangeJson("/api/tasks/" + taskId, HttpMethod.GET, null, managerBToken).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchangeJson("/api/tasks/" + taskId, HttpMethod.PATCH, Map.of("version", 1, "priority", "Critical"), managerBToken).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchangeJson("/api/tasks", HttpMethod.POST, Map.of(
                "title", "Unauthorized task",
                "projectId", projectId,
                "assigneeId", emp2Id,
                "deadline", deadline,
                "priority", "Low"
        ), managerBToken).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Employee 2 cannot read or update Employee 1's task (direct or list)
        ResponseEntity<JsonNode> emp2List = exchangeJson("/api/tasks", HttpMethod.GET, null, emp2Token);
        assertThat(emp2List.getBody().get("items")).isEmpty();
        assertThat(exchangeJson("/api/tasks?assigneeId=" + emp1Id, HttpMethod.GET, null, emp2Token).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchangeJson("/api/tasks/" + taskId, HttpMethod.GET, null, emp2Token).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchangeJson("/api/tasks/" + taskId, HttpMethod.PATCH, Map.of("version", 1, "status", "In Progress"), emp2Token).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        // Employee 1 can update status, but cannot update priority/deadline/assignee/title
        ResponseEntity<JsonNode> emp1ForbiddenPriority = exchangeJson(
                "/api/tasks/" + taskId,
                HttpMethod.PATCH,
                Map.of("version", 1, "priority", "Critical"),
                emp1Token
        );
        assertThat(emp1ForbiddenPriority.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<JsonNode> emp1StatusOk = exchangeJson(
                "/api/tasks/" + taskId,
                HttpMethod.PATCH,
                Map.of("version", 1, "status", "In Progress"),
                emp1Token
        );
        assertThat(emp1StatusOk.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(emp1StatusOk.getBody().get("status").asText()).isEqualTo("In Progress");
        assertThat(emp1StatusOk.getBody().get("version").asLong()).isEqualTo(2L);

        // Employee cannot delete task
        assertThat(exchangeJson("/api/tasks/" + taskId + "?version=2", HttpMethod.DELETE, null, emp1Token).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void archivingProjectBlocksTaskMutationsAndDeletingTaskRetainsAuditHistory() {
        String adminToken = seedAdminAndLogin("admin@example.test", "admin-pass-1");
        String managerToken = createUserAndLogin(adminToken, "Manager", "mgr@example.test", "mgr-pass-1", UserRole.MANAGER);
        String empToken = createUserAndLogin(adminToken, "Dev", "dev@example.test", "dev-pass-1", UserRole.EMPLOYEE);
        Long empId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'dev@example.test'", Long.class);

        long projectId = exchangeJson(
                "/api/projects",
                HttpMethod.POST,
                Map.of("name", "Legacy System", "description", "To be archived"),
                managerToken
        ).getBody().get("id").asLong();

        long taskId = exchangeJson(
                "/api/tasks",
                HttpMethod.POST,
                Map.of(
                        "title", "Export archive",
                        "projectId", projectId,
                        "assigneeId", empId,
                        "deadline", Instant.now().plus(1, ChronoUnit.DAYS).toString(),
                        "priority", "Medium"
                ),
                managerToken
        ).getBody().get("id").asLong();

        // Archive project
        ResponseEntity<JsonNode> archiveRes = exchangeJson(
                "/api/projects/" + projectId,
                HttpMethod.PATCH,
                Map.of("archived", true),
                managerToken
        );
        assertThat(archiveRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(archiveRes.getBody().get("archived").asBoolean()).isTrue();

        // Creating, editing, or deleting a task in archived project returns 409
        assertThat(exchangeJson("/api/tasks", HttpMethod.POST, Map.of(
                "title", "Should fail",
                "projectId", projectId,
                "assigneeId", empId,
                "deadline", Instant.now().plus(1, ChronoUnit.DAYS).toString(),
                "priority", "Low"
        ), managerToken).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        assertThat(exchangeJson("/api/tasks/" + taskId, HttpMethod.PATCH,
                Map.of("version", 1, "status", "Completed"), empToken).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        assertThat(exchangeJson("/api/tasks/" + taskId + "?version=1", HttpMethod.DELETE, null, managerToken).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // Unarchive and delete task, verifying audit log survives deletion
        assertThat(exchangeJson("/api/projects/" + projectId, HttpMethod.PATCH,
                Map.of("archived", false), managerToken).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> delRes = exchangeJson(
                "/api/tasks/" + taskId + "?version=1", HttpMethod.DELETE, null, managerToken);
        assertThat(delRes.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(exchangeJson("/api/tasks/" + taskId, HttpMethod.GET, null, managerToken).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<JsonNode> retainedHistory = exchangeJson(
                "/api/activity?taskId=" + taskId, HttpMethod.GET, null, managerToken);
        assertThat(retainedHistory.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(retainedHistory.getBody().get("items").toString()).contains("TASK_DELETED");

        // Notification preserved with taskId = null after deletion
        ResponseEntity<JsonNode> empNotifications = exchangeJson("/api/notifications", HttpMethod.GET, null, empToken);
        assertThat(empNotifications.getBody().get("notifications").get("items")).hasSize(1);
        assertThat(empNotifications.getBody().get("notifications").get("items").get(0).get("taskId").isNull()).isTrue();
    }
}
