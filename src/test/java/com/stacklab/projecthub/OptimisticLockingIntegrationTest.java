package com.stacklab.projecthub;

import com.fasterxml.jackson.databind.JsonNode;
import com.stacklab.projecthub.domain.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

class OptimisticLockingIntegrationTest extends AbstractIntegrationTest {

    @Test
    void staleUpdateAndStaleDeleteReturn409WithZeroSideEffectsWhilePreservingFirstUpdate() {
        String adminToken = seedAdminAndLogin("admin@example.test", "admin-pass-1");
        String mgrToken = createUserAndLogin(adminToken, "Manager", "mgr@example.test", "mgr-pass-1", UserRole.MANAGER);
        createUserAndLogin(adminToken, "Emp 1", "e1@example.test", "emp-pass-1", UserRole.EMPLOYEE);
        createUserAndLogin(adminToken, "Emp 2", "e2@example.test", "emp-pass-2", UserRole.EMPLOYEE);

        Long emp1Id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e1@example.test'", Long.class);
        Long emp2Id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e2@example.test'", Long.class);

        long projectId = exchangeJson("/api/projects", HttpMethod.POST, Map.of("name", "Concurrency Project"), mgrToken)
                .getBody().get("id").asLong();

        ResponseEntity<JsonNode> created = exchangeJson(
                "/api/tasks",
                HttpMethod.POST,
                Map.of(
                        "title", "Initial Title",
                        "projectId", projectId,
                        "assigneeId", emp1Id,
                        "deadline", Instant.now().plus(2, ChronoUnit.DAYS).toString(),
                        "priority", "Medium"
                ),
                mgrToken
        );
        long taskId = created.getBody().get("id").asLong();

        // Both Client A and Client B read version 1
        long clientAVersion = exchangeJson("/api/tasks/" + taskId, HttpMethod.GET, null, mgrToken)
                .getBody().get("version").asLong();
        long clientBVersion = exchangeJson("/api/tasks/" + taskId, HttpMethod.GET, null, mgrToken)
                .getBody().get("version").asLong();
        assertThat(clientAVersion).isEqualTo(1L);
        assertThat(clientBVersion).isEqualTo(1L);

        // Client A saves successfully -> advances version to 2
        ResponseEntity<JsonNode> clientASave = exchangeJson(
                "/api/tasks/" + taskId,
                HttpMethod.PATCH,
                Map.of("version", clientAVersion, "title", "Client A Winner", "priority", "High"),
                mgrToken
        );
        assertThat(clientASave.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(clientASave.getBody().get("version").asLong()).isEqualTo(2L);

        long notifCountBeforeConflict = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications", Long.class);
        long activityCountBeforeConflict = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM activity_logs", Long.class);

        // Client B tries a conflicting edit + reassignment using stale version 1 -> 409 Conflict
        ResponseEntity<JsonNode> clientBSave = exchangeJson(
                "/api/tasks/" + taskId,
                HttpMethod.PATCH,
                Map.of("version", clientBVersion, "title", "Client B Stale", "assigneeId", emp2Id),
                mgrToken
        );
        assertThat(clientBSave.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(clientBSave.getBody().get("code").asText()).isEqualTo("OPTIMISTIC_LOCK_CONFLICT");
        assertThat(clientBSave.getBody().get("currentVersion").asLong()).isEqualTo(2L);

        // Stale delete also returns 409 Conflict
        ResponseEntity<JsonNode> staleDelete = exchangeJson(
                "/api/tasks/" + taskId + "?version=1", HttpMethod.DELETE, null, mgrToken);
        assertThat(staleDelete.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Verify Client A's edit survived intact and zero side effects were left by Client B
        ResponseEntity<JsonNode> reloaded = exchangeJson("/api/tasks/" + taskId, HttpMethod.GET, null, mgrToken);
        assertThat(reloaded.getBody().get("title").asText()).isEqualTo("Client A Winner");
        assertThat(reloaded.getBody().get("assigneeId").asLong()).isEqualTo(emp1Id);
        assertThat(reloaded.getBody().get("version").asLong()).isEqualTo(2L);

        long notifCountAfter = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications", Long.class);
        long activityCountAfter = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM activity_logs", Long.class);
        assertThat(notifCountAfter).isEqualTo(notifCountBeforeConflict);
        assertThat(activityCountAfter).isEqualTo(activityCountBeforeConflict);
    }

    @Test
    void concurrentOverlappingHttpEditsAtSameVersionAllowOnlyOneWinnerInPostgres() throws Exception {
        String adminToken = seedAdminAndLogin("admin@example.test", "admin-pass-1");
        String mgrToken = createUserAndLogin(adminToken, "Manager", "mgr@example.test", "mgr-pass-1", UserRole.MANAGER);
        createUserAndLogin(adminToken, "Emp 1", "e1@example.test", "emp-pass-1", UserRole.EMPLOYEE);
        createUserAndLogin(adminToken, "Emp 2", "e2@example.test", "emp-pass-2", UserRole.EMPLOYEE);

        Long emp1Id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e1@example.test'", Long.class);
        Long emp2Id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = 'e2@example.test'", Long.class);

        long projectId = exchangeJson("/api/projects", HttpMethod.POST, Map.of("name", "Race Project"), mgrToken)
                .getBody().get("id").asLong();

        long taskId = exchangeJson("/api/tasks", HttpMethod.POST, Map.of(
                "title", "Contended Task",
                "projectId", projectId,
                "assigneeId", emp1Id,
                "deadline", Instant.now().plus(3, ChronoUnit.DAYS).toString(),
                "priority", "Medium"
        ), mgrToken).getBody().get("id").asLong();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try {
            Callable<ResponseEntity<JsonNode>> callA = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return exchangeJson("/api/tasks/" + taskId, HttpMethod.PATCH,
                        Map.of("version", 1, "title", "Race Winner A", "assigneeId", emp2Id), mgrToken);
            };
            Callable<ResponseEntity<JsonNode>> callB = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return exchangeJson("/api/tasks/" + taskId, HttpMethod.PATCH,
                        Map.of("version", 1, "title", "Race Winner B", "assigneeId", emp2Id), mgrToken);
            };

            List<Future<ResponseEntity<JsonNode>>> futures = pool.invokeAll(List.of(callA, callB));
            ResponseEntity<JsonNode> r1 = futures.get(0).get(10, TimeUnit.SECONDS);
            ResponseEntity<JsonNode> r2 = futures.get(1).get(10, TimeUnit.SECONDS);

            List<Integer> statuses = List.of(r1.getStatusCode().value(), r2.getStatusCode().value());
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);

            ResponseEntity<JsonNode> latest = exchangeJson("/api/tasks/" + taskId, HttpMethod.GET, null, mgrToken);
            assertThat(latest.getBody().get("version").asLong()).isEqualTo(2L);

            // Exactly 2 notifications total: 1 from initial creation + 1 from the winning reassignment
            long totalNotifs = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications", Long.class);
            assertThat(totalNotifs).isEqualTo(2L);
        } finally {
            pool.shutdownNow();
        }
    }
}
