package com.stacklab.projecthub;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AuthAndSecurityIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void employeeRegistrationStoresBcryptHashLogsInAndRejectsDuplicatesAndInvalidInput() {
        ResponseEntity<JsonNode> reg = exchangeJson(
                "/api/auth/register",
                HttpMethod.POST,
                Map.of("fullName", "Alice Employee", "email", "Alice@Example.Test", "password", "pass-alice-1"),
                null
        );

        assertThat(reg.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(reg.getBody().get("accessToken").asText()).isNotBlank();
        assertThat(reg.getBody().get("user").get("role").asText()).isEqualTo("EMPLOYEE");
        assertThat(reg.getBody().get("user").get("email").asText()).isEqualTo("alice@example.test");

        String storedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE email = 'alice@example.test'",
                String.class
        );
        assertThat(storedHash).startsWith("$2");
        assertThat(storedHash).isNotEqualTo("pass-alice-1");
        assertThat(passwordEncoder.matches("pass-alice-1", storedHash)).isTrue();

        ResponseEntity<JsonNode> duplicate = exchangeJson(
                "/api/auth/register",
                HttpMethod.POST,
                Map.of("fullName", "Alice Two", "email", "ALICE@example.test", "password", "pass-alice-2"),
                null
        );
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(duplicate.getBody().get("code").asText()).isEqualTo("DUPLICATE_EMAIL");

        ResponseEntity<JsonNode> invalid = exchangeJson(
                "/api/auth/register",
                HttpMethod.POST,
                Map.of("fullName", "A", "email", "not-an-email", "password", "123"),
                null
        );
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getBody().get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(invalid.getBody().has("fieldErrors")).isTrue();
    }

    @Test
    void publicRegistrationBlocksRoleEscalationAndMissingOrTamperedTokensReturn401() {
        ResponseEntity<JsonNode> escalate = exchangeJson(
                "/api/auth/register",
                HttpMethod.POST,
                Map.of("fullName", "Escalator", "email", "esc@example.test", "password", "pass-esc-1", "role", "ADMIN"),
                null
        );
        assertThat(escalate.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(escalate.getBody().get("code").asText()).isEqualTo("ROLE_ESCALATION_BLOCKED");

        ResponseEntity<JsonNode> missingToken = exchangeJson("/api/tasks", HttpMethod.GET, null, null);
        assertThat(missingToken.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(missingToken.getBody().get("code").asText()).isEqualTo("AUTH_REQUIRED");

        ResponseEntity<JsonNode> invalidToken = exchangeJson("/api/tasks", HttpMethod.GET, null, "invalid.jwt.token");
        assertThat(invalidToken.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(invalidToken.getBody().get("code").asText()).isEqualTo("INVALID_TOKEN");
    }

    @Test
    void deactivatedUserCannotUseExistingJwtOrLogInAgain() {
        String adminToken = seedAdminAndLogin("admin@example.test", "admin-pass-1");
        String empToken = registerAndGetToken("Target Employee", "target@example.test", "emp-pass-1");
        Long empId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE email = 'target@example.test'", Long.class);

        ResponseEntity<JsonNode> beforeDeactivation = exchangeJson("/api/auth/me", HttpMethod.GET, null, empToken);
        assertThat(beforeDeactivation.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> deactivate = exchangeJson(
                "/api/users/" + empId,
                HttpMethod.PATCH,
                Map.of("active", false),
                adminToken
        );
        assertThat(deactivate.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(deactivate.getBody().get("active").asBoolean()).isFalse();

        ResponseEntity<JsonNode> existingTokenBlocked = exchangeJson("/api/auth/me", HttpMethod.GET, null, empToken);
        assertThat(existingTokenBlocked.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(existingTokenBlocked.getBody().get("code").asText()).isEqualTo("ACCOUNT_DEACTIVATED");

        ResponseEntity<JsonNode> loginBlocked = exchangeJson(
                "/api/auth/login",
                HttpMethod.POST,
                Map.of("email", "target@example.test", "password", "emp-pass-1"),
                null
        );
        assertThat(loginBlocked.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(loginBlocked.getBody().get("code").asText()).isEqualTo("ACCOUNT_DEACTIVATED");
    }

    @Test
    void healthEndpointRevealsNoSecretsAndUnknownApiPathReturnsJson404() {
        ResponseEntity<JsonNode> health = exchangeJson("/api/health", HttpMethod.GET, null, null);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody().get("status").asText()).isEqualTo("UP");
        assertThat(health.getBody().get("database").asText()).isEqualTo("UP");

        String token = registerAndGetToken("Viewer", "viewer@example.test", "viewer-pass-1");
        ResponseEntity<JsonNode> unknownApi = exchangeJson("/api/does-not-exist", HttpMethod.GET, null, token);
        assertThat(unknownApi.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(unknownApi.getBody().get("status").asInt()).isEqualTo(404);

        ResponseEntity<String> rootHtml = restTemplate.getForEntity("/", String.class);
        assertThat(rootHtml.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rootHtml.getBody()).contains("Stacklab Project Hub");

        ResponseEntity<String> spaLoginHtml = restTemplate.getForEntity("/login", String.class);
        assertThat(spaLoginHtml.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(spaLoginHtml.getBody()).contains("Stacklab Project Hub");
    }
}
