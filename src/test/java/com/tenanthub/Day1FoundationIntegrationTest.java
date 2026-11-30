package com.tenanthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tenanthub.organization.domain.OrganizationRepository;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import com.tenanthub.tenant.application.TenantContext;
import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.project.ProjectService;
import com.tenanthub.common.exception.ConflictException;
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
import org.springframework.jdbc.core.JdbcTemplate;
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
        registry.add("TENANTHUB_MIGRATION_USERNAME", () -> "tenanthub_migrator");
        registry.add("TENANTHUB_MIGRATION_PASSWORD", () -> "test-migration-password");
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

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private javax.sql.DataSource dataSource;

    @Test
    void tenantDatabaseScopeIsClearedWhenTheSameConnectionIsReused() throws Exception {
        RegistrationResult first = registerAndDiscoverOrganization("Pool First", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        RegistrationResult second = registerAndDiscoverOrganization("Pool Second", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        projectService.create(new TenantContext(first.userId(), UUID.fromString(first.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER), "First project");
        projectService.create(new TenantContext(second.userId(), UUID.fromString(second.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER), "Second project");

        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var scope = connection.prepareStatement("select set_config('app.current_user_id', ?, true), set_config('app.current_organization_id', ?, true)")) {
                scope.setString(1, first.userId().toString());
                scope.setString(2, first.organizationId());
                scope.execute();
                try (var query = connection.createStatement(); var rows = query.executeQuery("select name from projects")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString(1)).isEqualTo("First project");
                    assertThat(rows.next()).isFalse();
                }
                connection.commit();
                try (var query = connection.createStatement(); var rows = query.executeQuery("select count(*) from projects")) {
                    rows.next();
                    assertThat(rows.getInt(1)).isZero();
                }
                connection.commit();
                scope.setString(1, second.userId().toString());
                scope.setString(2, second.organizationId());
                scope.execute();
                try (var query = connection.createStatement(); var rows = query.executeQuery("select name from projects")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString(1)).isEqualTo("Second project");
                    assertThat(rows.next()).isFalse();
                }
                connection.rollback();
            }
        }
    }

    @Test
    void malformedBearerTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/me/organizations").header(AUTHORIZATION, "Bearer malformed"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passwordsLongerThanBcryptByteLimitAreRejected() throws Exception {
        String password = "\u00e9".repeat(40);
        String payload = "{\"email\":\"test@example.com\",\"password\":\"" + password + "\"}";
        mockMvc.perform(post("/api/v1/auth/login").contentType("application/json")
                .characterEncoding("UTF-8").content(payload)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
        String registration = "{\"displayName\":\"Test\",\"organizationName\":\"Test\",\"email\":\"test@example.com\",\"password\":\"" + password + "\"}";
        mockMvc.perform(post("/api/v1/auth/register").contentType("application/json")
                .characterEncoding("UTF-8").content(registration)).andExpect(status().isBadRequest());
    }

    @Test
    void malformedInputReturnsBadRequestRatherThanServerError() throws Exception {
        RegistrationResult owner = registerAndDiscoverOrganization("Input Owner", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        mockMvc.perform(post("/api/v1/projects").header(AUTHORIZATION, "Bearer " + owner.accessToken())
                .header("X-Organization-Id", owner.organizationId()).contentType("application/json").content("{"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/projects/not-a-uuid/tasks").header(AUTHORIZATION, "Bearer " + owner.accessToken())
                .header("X-Organization-Id", owner.organizationId())).andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/projects/" + UUID.randomUUID() + "/tasks/" + UUID.randomUUID() + "/status")
                .header(AUTHORIZATION, "Bearer " + owner.accessToken()).header("X-Organization-Id", owner.organizationId())
                .contentType("application/json").content("{\"status\":\"UNKNOWN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Autowired
    private ProjectService projectService;

    @Test
    void apiKeysAreHashedRevocableAndTenantIsolated() throws Exception {
        RegistrationResult alice = registerAndDiscoverOrganization("Key Alice", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        RegistrationResult bob = registerAndDiscoverOrganization("Key Bob", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        var created = mockMvc.perform(post("/api/v1/api-keys").header(AUTHORIZATION, "Bearer " + alice.accessToken())
                .header("X-Organization-Id", alice.organizationId()).contentType("application/json").content("{\"name\":\"automation\"}"))
                .andExpect(status().isCreated()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", "no-store")).andReturn();
        var payload = objectMapper.readTree(created.getResponse().getContentAsString());
        String id = payload.get("id").asText();
        String secret = payload.get("secret").asText();
        assertThat(secret).startsWith("thk_");
        mockMvc.perform(get("/api/v1/projects").header("X-API-Key", secret)
                .header("X-Organization-Id", alice.organizationId())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/projects").header("X-API-Key", secret)
                .header("X-Organization-Id", bob.organizationId())).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/projects").header("X-API-Key", secret)
                .header("X-Organization-Id", alice.organizationId()).contentType("application/json").content("{\"name\":\"no\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/api-keys").header("X-API-Key", secret)
                .header("X-Organization-Id", alice.organizationId())).andExpect(status().isForbidden());
        String hash = transactionTemplate.execute(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(alice.userId(), UUID.fromString(alice.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER));
            return jdbcTemplate.queryForObject("select key_hash from api_keys where id = ?", String.class, UUID.fromString(id));
        });
        assertThat(hash).hasSize(64).doesNotContain(secret);
        var list = mockMvc.perform(get("/api/v1/api-keys").header(AUTHORIZATION, "Bearer " + alice.accessToken())
                .header("X-Organization-Id", alice.organizationId())).andExpect(status().isOk()).andReturn();
        assertThat(list.getResponse().getContentAsString()).doesNotContain(secret).doesNotContain(hash);
        mockMvc.perform(delete("/api/v1/api-keys/" + id).header(AUTHORIZATION, "Bearer " + bob.accessToken())
                .header("X-Organization-Id", bob.organizationId())).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/api-keys/" + id).header(AUTHORIZATION, "Bearer " + alice.accessToken())
                .header("X-Organization-Id", alice.organizationId())).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/projects").header("X-API-Key", secret)
                .header("X-Organization-Id", alice.organizationId())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/api-keys/" + id).header(AUTHORIZATION, "Bearer " + alice.accessToken())
                .header("X-Organization-Id", alice.organizationId())).andExpect(status().isNotFound());
    }

    @Test
    void concurrentProjectCreationCannotExceedQuota() throws Exception {
        RegistrationResult owner = registerAndDiscoverOrganization("Quota Owner", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        TenantContext context = new TenantContext(owner.userId(), UUID.fromString(owner.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER);
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(12)) {
            var results = new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int i = 0; i < 12; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    try {
                        projectService.create(context, "Concurrent project");
                        return true;
                    } catch (ConflictException ex) {
                        return false;
                    }
                }));
            }
            start.countDown();
            int successes = 0;
            for (var result : results) {
                if (result.get(30, java.util.concurrent.TimeUnit.SECONDS)) successes++;
            }
            assertThat(successes).isEqualTo(10);
        }
        assertThat(projectService.list(context)).hasSize(10);
        mockMvc.perform(get("/api/v1/quotas/projects").header(AUTHORIZATION, "Bearer " + owner.accessToken())
                .header("X-Organization-Id", owner.organizationId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.used").value(10)).andExpect(jsonPath("$.limit").value(10));
    }

    @Test
    void ownerCanAddMemberButMemberCannotEscalateOrWriteAcrossTenants() throws Exception {
        RegistrationResult owner = registerAndDiscoverOrganization("Member Owner", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        RegistrationResult member = registerAndDiscoverOrganization("Member User", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        RegistrationResult outsider = registerAndDiscoverOrganization("Member Outsider", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        String memberPayload = "{\"userId\":\"" + member.userId() + "\",\"role\":\"MEMBER\"}";
        var added = mockMvc.perform(post("/api/v1/members").header(AUTHORIZATION, "Bearer " + owner.accessToken())
                .header("X-Organization-Id", owner.organizationId()).contentType("application/json").content(memberPayload))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("MEMBER")).andReturn();
        String membershipId = objectMapper.readTree(added.getResponse().getContentAsString()).get("membershipId").asText();
        mockMvc.perform(get("/api/v1/members").header(AUTHORIZATION, "Bearer " + owner.accessToken())
                .header("X-Organization-Id", owner.organizationId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/v1/tenant/context").header(AUTHORIZATION, "Bearer " + member.accessToken())
                .header("X-Organization-Id", owner.organizationId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MEMBER"));
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(member.userId(), UUID.fromString(owner.organizationId()), UUID.randomUUID(), OrganizationRole.MEMBER));
            jdbcTemplate.update("insert into projects (id, organization_id, name) values (?, ?, ?)",
                    UUID.randomUUID(), UUID.fromString(owner.organizationId()), "Unauthorized project");
        })).hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class).rootCause().hasMessageContaining("row-level security");
        assertThatThrownBy(() -> projectService.create(new TenantContext(member.userId(), UUID.fromString(owner.organizationId()),
                UUID.randomUUID(), OrganizationRole.ADMIN), "Stale role project"))
                .hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class).rootCause().hasMessageContaining("row-level security");
        String outsiderPayload = "{\"userId\":\"" + outsider.userId() + "\",\"role\":\"ADMIN\"}";
        mockMvc.perform(post("/api/v1/members").header(AUTHORIZATION, "Bearer " + member.accessToken())
                .header("X-Organization-Id", owner.organizationId()).contentType("application/json").content(outsiderPayload))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/audit-events").header(AUTHORIZATION, "Bearer " + owner.accessToken())
                .header("X-Organization-Id", owner.organizationId())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("MEMBER_ADDED"));
        mockMvc.perform(get("/api/v1/audit-events").header(AUTHORIZATION, "Bearer " + member.accessToken())
                .header("X-Organization-Id", owner.organizationId())).andExpect(status().isForbidden());
        Integer visibleAuditEvents = transactionTemplate.execute(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(outsider.userId(), UUID.fromString(outsider.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER));
            return jdbcTemplate.queryForObject("select count(*) from audit_events", Integer.class);
        });
        assertThat(visibleAuditEvents).isZero();
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(member.userId(), UUID.fromString(owner.organizationId()), UUID.randomUUID(), OrganizationRole.MEMBER));
            jdbcTemplate.update("insert into memberships (id, organization_id, user_id, role, active, created_at, updated_at) values (?, ?, ?, 'ADMIN', true, now(), now())",
                    UUID.randomUUID(), UUID.fromString(owner.organizationId()), outsider.userId());
        })).hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class).rootCause().hasMessageContaining("row-level security");
        assertThatThrownBy(() -> jdbcTemplate.execute("select * from app.membership_authorization"))
                .hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class);
        mockMvc.perform(delete("/api/v1/members/" + membershipId).header(AUTHORIZATION, "Bearer " + owner.accessToken())
                .header("X-Organization-Id", owner.organizationId())).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/tenant/context").header(AUTHORIZATION, "Bearer " + member.accessToken())
                .header("X-Organization-Id", owner.organizationId())).andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/members/" + membershipId).header(AUTHORIZATION, "Bearer " + owner.accessToken())
                .header("X-Organization-Id", owner.organizationId()).contentType("application/json")
                .content("{\"role\":\"ADMIN\",\"active\":true}")).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/tenant/context").header(AUTHORIZATION, "Bearer " + member.accessToken())
                .header("X-Organization-Id", owner.organizationId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(patch("/api/v1/members/" + membershipId).header(AUTHORIZATION, "Bearer " + member.accessToken())
                .header("X-Organization-Id", owner.organizationId()).contentType("application/json")
                .content("{\"role\":\"ADMIN\",\"active\":true}")).andExpect(status().isForbidden());
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(owner.userId(), UUID.fromString(owner.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER));
            jdbcTemplate.update("update memberships set role = 'OWNER' where id = ?", UUID.fromString(membershipId));
        })).hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class).rootCause().hasMessageContaining("row-level security");
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(owner.userId(), UUID.fromString(owner.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER));
            jdbcTemplate.update("insert into memberships (id, organization_id, user_id, role, active, created_at, updated_at) values (?, ?, ?, 'MEMBER', true, now(), now())",
                    UUID.randomUUID(), UUID.fromString(outsider.organizationId()), member.userId());
        })).hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class).rootCause().hasMessageContaining("row-level security");
    }

    @Test
    void healthProbesArePublicButOtherManagementEndpointsAreProtected() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/env")).andExpect(status().is4xxClientError());
    }

    @Test
    void runtimeRoleCannotBypassRlsOrAlterProtectedTables() {
        Boolean bypassesRls = jdbcTemplate.queryForObject(
                "select rolsuper or rolbypassrls from pg_roles where rolname = current_user", Boolean.class);
        Boolean ownsTable = jdbcTemplate.queryForObject(
                "select pg_get_userbyid(relowner) = current_user from pg_class where oid = 'public.projects'::regclass", Boolean.class);
        assertThat(bypassesRls).isFalse();
        assertThat(ownsTable).isFalse();
        assertThatThrownBy(() -> jdbcTemplate.execute("alter table projects disable row level security"))
                .hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class);
    }

    @Test
    void tasksEnforceTenantIsolationAtBothLayers() throws Exception {
        RegistrationResult alice = registerAndDiscoverOrganization("Task Alice", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        RegistrationResult bob = registerAndDiscoverOrganization("Task Bob", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        MvcResult project = mockMvc.perform(post("/api/v1/projects").header(AUTHORIZATION, "Bearer " + bob.accessToken())
                .header("X-Organization-Id", bob.organizationId()).contentType("application/json").content("{\"name\":\"Bob project\"}"))
                .andExpect(status().isCreated()).andReturn();
        String projectId = objectMapper.readTree(project.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/tasks").header(AUTHORIZATION, "Bearer " + bob.accessToken())
                .header("X-Organization-Id", bob.organizationId()).contentType("application/json").content("{\"title\":\"Bob task\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("TODO"));
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/tasks").header(AUTHORIZATION, "Bearer " + alice.accessToken())
                .header("X-Organization-Id", alice.organizationId())).andExpect(status().isNotFound());
        Integer visible = transactionTemplate.execute(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(alice.userId(), UUID.fromString(alice.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER));
            return jdbcTemplate.queryForObject("select count(*) from tasks", Integer.class);
        });
        assertThat(visible).isZero();
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(alice.userId(), UUID.fromString(alice.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER));
            jdbcTemplate.update("insert into tasks (id, organization_id, project_id, title) values (?, ?, ?, ?)",
                    UUID.randomUUID(), UUID.fromString(bob.organizationId()), UUID.fromString(projectId), "forged");
        })).hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class).rootCause().hasMessageContaining("row-level security");
    }

    @Test
    void projectsAreScopedByApplicationAndDatabase() throws Exception {
        RegistrationResult alice = registerAndDiscoverOrganization("Project Alice", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        RegistrationResult bob = registerAndDiscoverOrganization("Project Bob", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        mockMvc.perform(post("/api/v1/projects").header(AUTHORIZATION, "Bearer " + bob.accessToken())
                .header("X-Organization-Id", bob.organizationId()).contentType("application/json").content("{\"name\":\"Bob project\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/projects").header(AUTHORIZATION, "Bearer " + alice.accessToken())
                .header("X-Organization-Id", alice.organizationId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        Integer visible = transactionTemplate.execute(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(alice.userId(), UUID.fromString(alice.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER));
            return jdbcTemplate.queryForObject("select count(*) from projects", Integer.class);
        });
        assertThat(visible).isZero();
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            postgresRlsSessionContext.applyTenantScope(new TenantContext(alice.userId(), UUID.fromString(alice.organizationId()), UUID.randomUUID(), OrganizationRole.OWNER));
            jdbcTemplate.update("insert into projects (id, organization_id, name) values (?, ?, ?)",
                    UUID.randomUUID(), UUID.fromString(bob.organizationId()), "Forged project");
        })).hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class)
                .rootCause().hasMessageContaining("row-level security");
    }

    @Test
    void rlsRejectsUnscopedOrganizationInsert() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.update("insert into users (id, email, display_name, password_hash, created_at, updated_at) values (?, ?, ?, ?, now(), now())",
                    userId, userId + "@example.com", "Test", "hash");
            jdbcTemplate.update("insert into organizations (id, name, slug, created_by_user_id, created_at, updated_at) values (?, ?, ?, ?, now(), now())",
                    organizationId, "Test", organizationId.toString(), userId);
        })).hasRootCauseInstanceOf(java.sql.SQLException.class);
    }

    @Test
    void rlsRejectsOwnerInsertionForAnExistingOrganization() throws Exception {
        RegistrationResult alice = registerAndDiscoverOrganization(
                "Rls Alice", UUID.randomUUID() + "@example.com", "StrongPassword123", UUID.randomUUID().toString());
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            postgresRlsSessionContext.applyRegistrationScope(alice.userId(), UUID.fromString(alice.organizationId()));
            jdbcTemplate.update("insert into memberships (id, user_id, organization_id, role, active, created_at, updated_at) values (?, ?, ?, 'OWNER', true, now(), now())",
                    UUID.randomUUID(), alice.userId(), UUID.fromString(alice.organizationId()));
        })).hasRootCauseInstanceOf(java.sql.SQLException.class);
    }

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
                .andExpect(jsonPath("$.organizationSlug").value(org.hamcrest.Matchers.startsWith("acme-")))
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
