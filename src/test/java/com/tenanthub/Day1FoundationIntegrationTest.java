package com.tenanthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tenanthub.organization.domain.OrganizationRepository;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(classes = TenantHubApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class Day1FoundationIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withDatabaseName("tenanthub")
            .withUsername("postgres")
            .withPassword("postgres")
            .withInitScript("db/test-init/01-create-app-user.sql");

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("TENANTHUB_DB_URL", postgres::getJdbcUrl);
        registry.add("TENANTHUB_DB_USERNAME", () -> "tenanthub_app");
        registry.add("TENANTHUB_DB_PASSWORD", () -> "tenanthub");
        registry.add("TENANTHUB_JWT_SECRET", () -> "this-is-a-test-secret-with-at-least-thirty-two-bytes");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private PostgresRlsSessionContext postgresRlsSessionContext;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Test
    void registrationLoginTenantResolutionAndRlsIsolationWorkTogether() throws Exception {
        RegistrationResult alice = registerAndDiscoverOrganization(
                "Alice",
                "alice@example.com",
                "StrongPassword123",
                "Acme"
        );
        RegistrationResult bob = registerAndDiscoverOrganization(
                "Bob",
                "bob@example.com",
                "StrongPassword123",
                "Globex"
        );

        mockMvc.perform(get("/api/v1/tenant/context")
                        .header(AUTHORIZATION, "Bearer " + alice.accessToken())
                        .header("X-Organization-Id", alice.organizationId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationSlug").value("acme"))
                .andExpect(jsonPath("$.role").value("OWNER"));

        mockMvc.perform(get("/api/v1/tenant/context")
                        .header(AUTHORIZATION, "Bearer " + alice.accessToken())
                        .header("X-Organization-Id", bob.organizationId()))
                .andExpect(status().isForbidden());

        boolean crossTenantOrganizationVisible = transactionTemplate.execute(status -> {
            postgresRlsSessionContext.applyAuthenticatedUserScope(alice.userId());
            return organizationRepository.findById(UUID.fromString(bob.organizationId())).isPresent();
        });

        assertThat(crossTenantOrganizationVisible)
                .as("RLS should block a repository lookup even if application code asks for another tenant's organization id")
                .isFalse();
    }

    private RegistrationResult registerAndDiscoverOrganization(
            String displayName,
            String email,
            String password,
            String organizationName
    ) throws Exception {
        String registerPayload = """
                {
                  "displayName": "%s",
                  "email": "%s",
                  "password": "%s",
                  "organizationName": "%s"
                }
                """.formatted(displayName, email, password, organizationName);

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType("application/json")
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode authNode = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String accessToken = authNode.get("accessToken").asText();
        UUID userId = UUID.fromString(authNode.get("userId").asText());

        MvcResult organizationsResult = mockMvc.perform(get("/api/v1/me/organizations")
                        .header(AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode organizations = objectMapper.readTree(organizationsResult.getResponse().getContentAsString());
        String organizationId = organizations.get(0).get("organizationId").asText();

        return new RegistrationResult(userId, accessToken, organizationId);
    }

    private record RegistrationResult(UUID userId, String accessToken, String organizationId) {
    }
}
