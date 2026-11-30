package com.stacklab.projecthub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stacklab.projecthub.domain.enums.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest {

    private static final String EPHEMERAL_TEST_JWT_SECRET = generateEphemeralSecret();
    private static PostgreSQLContainer<?> postgresContainer;

    static {
        if (System.getenv("TEST_DB_URL") == null || System.getenv("TEST_DB_URL").isBlank()) {
            postgresContainer = new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("stacklabs_test")
                    .withUsername("stacklabs_test")
                    .withPassword("stacklabs_test");
            postgresContainer.start();
        }
    }

    @DynamicPropertySource
    static void registerDynamicProperties(DynamicPropertyRegistry registry) {
        String externalUrl = System.getenv("TEST_DB_URL");
        if (externalUrl != null && !externalUrl.isBlank()) {
            registry.add("spring.datasource.url", () -> externalUrl);
            registry.add("spring.datasource.username", () -> envOrDefault("TEST_DB_USERNAME", "postgres"));
            registry.add("spring.datasource.password", () -> envOrDefault("TEST_DB_PASSWORD", ""));
        } else {
            registry.add("spring.datasource.url", postgresContainer::getJdbcUrl);
            registry.add("spring.datasource.username", postgresContainer::getUsername);
            registry.add("spring.datasource.password", postgresContainer::getPassword);
        }
        registry.add("app.jwt.secret", () -> EPHEMERAL_TEST_JWT_SECRET);
        registry.add("app.jwt.expiration-seconds", () -> "3600");
        registry.add("app.seed.demo", () -> "false");
        registry.add("app.bootstrap.admin.email", () -> "");
        registry.add("app.bootstrap.admin.password", () -> "");
    }

    @Autowired
    protected TestRestTemplate restTemplate;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected ObjectMapper objectMapper;

    @BeforeEach
    void resetDatabase() {
        jdbcTemplate.execute("DELETE FROM activity_logs");
        jdbcTemplate.execute("DELETE FROM notifications");
        jdbcTemplate.execute("DELETE FROM tasks");
        jdbcTemplate.execute("DELETE FROM projects");
        jdbcTemplate.execute("DELETE FROM users");
    }

    protected HttpHeaders bearerHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    protected <T> ResponseEntity<JsonNode> exchangeJson(
            String url,
            HttpMethod method,
            Object body,
            String token) {
        HttpEntity<Object> entity = new HttpEntity<>(body, bearerHeaders(token));
        return restTemplate.exchange(url, method, entity, JsonNode.class);
    }

    protected String registerAndGetToken(String fullName, String email, String password) {
        ResponseEntity<JsonNode> res = exchangeJson(
                "/api/auth/register",
                HttpMethod.POST,
                Map.of("fullName", fullName, "email", email, "password", password),
                null
        );
        if (res.getStatusCode() != HttpStatus.CREATED) {
            throw new IllegalStateException("Failed to register test user: " + res.getBody());
        }
        return res.getBody().get("accessToken").asText();
    }

    protected String createUserAndLogin(
            String adminToken,
            String fullName,
            String email,
            String password,
            UserRole role) {
        ResponseEntity<JsonNode> created = exchangeJson(
                "/api/users",
                HttpMethod.POST,
                Map.of("fullName", fullName, "email", email, "password", password, "role", role.name()),
                adminToken
        );
        if (created.getStatusCode() != HttpStatus.CREATED) {
            throw new IllegalStateException("Failed to create user: " + created.getBody());
        }
        ResponseEntity<JsonNode> login = exchangeJson(
                "/api/auth/login",
                HttpMethod.POST,
                Map.of("email", email, "password", password),
                null
        );
        return login.getBody().get("accessToken").asText();
    }

    protected String seedAdminAndLogin(String email, String password) {
        String token = registerAndGetToken("Bootstrap Admin", email, password);
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE LOWER(email) = LOWER(?)", email);
        ResponseEntity<JsonNode> login = exchangeJson(
                "/api/auth/login",
                HttpMethod.POST,
                Map.of("email", email, "password", password),
                null
        );
        return login.getBody().get("accessToken").asText();
    }

    private static String envOrDefault(String key, String fallback) {
        String val = System.getenv(key);
        return val == null ? fallback : val;
    }

    private static String generateEphemeralSecret() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
