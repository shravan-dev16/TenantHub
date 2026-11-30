package com.tenanthub;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class MemberDirectoryMigrationTest {
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withDatabaseName("tenanthub").withUsername("postgres").withPassword("postgres")
            .withInitScript("db/test-init/01-create-app-user.sql");

    @Test
    void migrationBackfillsExistingMembershipsWithNonSuperuserOwner() throws Exception {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), "tenanthub_migrator", "test-migration-password")
                .target("7").load().migrate();
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        UUID organization = UUID.randomUUID();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
            try (var insert = connection.prepareStatement("insert into users(id,email,display_name,password_hash,created_at,updated_at) values (?, ?, 'test', 'hash', now(), now())")) {
                for (UUID id : new UUID[] {owner, member}) {
                    insert.setObject(1, id); insert.setString(2, id + "@example.com"); insert.executeUpdate();
                }
            }
            try (var insert = connection.prepareStatement("insert into organizations(id,name,slug,created_by_user_id,created_at,updated_at) values (?, 'test', ?, ?, now(), now())")) {
                insert.setObject(1, organization); insert.setString(2, organization.toString()); insert.setObject(3, owner); insert.executeUpdate();
            }
            try (var insert = connection.prepareStatement("insert into memberships(id,organization_id,user_id,role,active,created_at,updated_at) values (?, ?, ?, cast(? as membership_role), true, now(), now())")) {
                for (UUID id : new UUID[] {owner, member}) {
                    insert.setObject(1, UUID.randomUUID()); insert.setObject(2, organization); insert.setObject(3, id);
                    insert.setString(4, id.equals(owner) ? "OWNER" : "MEMBER"); insert.executeUpdate();
                }
            }
        }
        Flyway.configure().dataSource(postgres.getJdbcUrl(), "tenanthub_migrator", "test-migration-password").load().migrate();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), "tenanthub_app", "tenanthub")) {
            connection.setAutoCommit(false);
            try (var scope = connection.prepareStatement("select set_config('app.current_user_id', ?, true), set_config('app.current_organization_id', ?, true)")) {
                scope.setString(1, owner.toString()); scope.setString(2, organization.toString()); scope.execute();
            }
            try (var query = connection.prepareStatement("select count(*) from memberships where organization_id = ?")) {
                query.setObject(1, organization);
                try (var rows = query.executeQuery()) { rows.next(); assertThat(rows.getInt(1)).isEqualTo(2); }
            }
            connection.rollback();
        }
    }
}
