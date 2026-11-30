package com.tenanthub;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "tenanthub.rate-limit.enabled=true", "tenanthub.cache.enabled=true"
})
@ActiveProfiles("test")
@Testcontainers
@EnabledIfEnvironmentVariable(named = "TENANTHUB_TEST_REDIS_PORT", matches = "[0-9]+")
class RealHttpIntegrationTest {
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withDatabaseName("tenanthub").withUsername("postgres").withPassword("postgres")
            .withInitScript("db/test-init/01-create-app-user.sql");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("TENANTHUB_DB_URL", postgres::getJdbcUrl);
        registry.add("TENANTHUB_DB_USERNAME", () -> "tenanthub_app");
        registry.add("TENANTHUB_DB_PASSWORD", () -> "tenanthub");
        registry.add("TENANTHUB_MIGRATION_USERNAME", () -> "tenanthub_migrator");
        registry.add("TENANTHUB_MIGRATION_PASSWORD", () -> "test-migration-password");
        registry.add("spring.data.redis.port", () -> Integer.parseInt(System.getenv("TENANTHUB_TEST_REDIS_PORT")));
    }

    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void realHttpRequestsEnforceTenantIsolationWithRedisEnabled() throws Exception {
        var first = register();
        var second = register();
        var create = request("POST", "/api/v1/projects", first.token(), first.organization(), "{\"name\":\"Project\"}");
        assertThat(create.statusCode()).isEqualTo(201);
        var crossTenant = request("GET", "/api/v1/projects", first.token(), second.organization(), null);
        assertThat(crossTenant.statusCode()).isEqualTo(403);
        var ownProjects = request("GET", "/api/v1/projects", first.token(), first.organization(), null);
        assertThat(ownProjects.statusCode()).isEqualTo(200);
        assertThat(json.readTree(ownProjects.body()).size()).isEqualTo(1);
        var otherProjects = request("GET", "/api/v1/projects", second.token(), second.organization(), null);
        assertThat(otherProjects.statusCode()).isEqualTo(200);
        assertThat(json.readTree(otherProjects.body()).size()).isZero();
    }

    private Account register() throws Exception {
        String unique = UUID.randomUUID().toString();
        String body = "{\"displayName\":\"User\",\"email\":\"" + unique + "@example.com\",\"password\":\"StrongPassword123\",\"organizationName\":\"" + unique + "\"}";
        var registration = request("POST", "/api/v1/auth/register", null, null, body);
        assertThat(registration.statusCode()).isEqualTo(201);
        String token = json.readTree(registration.body()).get("accessToken").asText();
        var organizations = request("GET", "/api/v1/me/organizations", token, null, null);
        assertThat(organizations.statusCode()).isEqualTo(200);
        return new Account(token, json.readTree(organizations.body()).get(0).get("organizationId").asText());
    }

    private HttpResponse<String> request(String method, String path, String token, String tenant, String body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (tenant != null) builder.header("X-Organization-Id", tenant);
        if (body != null) builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private record Account(String token, String organization) {}
}
