package com.tenanthub.ratelimit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tenanthub.TenantHubApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(classes = TenantHubApplication.class, properties = {
        "tenanthub.rate-limit.enabled=true", "tenanthub.rate-limit.auth-requests-per-minute=2"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@EnabledIfEnvironmentVariable(named = "TENANTHUB_TEST_REDIS_PORT", matches = "[0-9]+")
class RateLimitHttpIntegrationTest {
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

    @Autowired MockMvc mvc;

    @Test
    void loginAttemptsAreThrottledBeforeAuthentication() throws Exception {
        String body = "{\"email\":\"not-found@example.com\",\"password\":\"StrongPassword123\"}";
        String peer = "2001:db8:" + java.util.UUID.randomUUID().toString().replace('-', ':');
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post("/api/v1/auth/login").with(request -> { request.setRemoteAddr(peer); return request; })
                    .contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/v1/auth/login").with(request -> { request.setRemoteAddr(peer); return request; })
                .contentType("application/json").content(body)).andExpect(status().isTooManyRequests());
    }
}
