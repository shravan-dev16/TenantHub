package com.tenanthub.project;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectRepository {
    private final JdbcTemplate jdbc;

    public ProjectRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ProjectService.ProjectResponse> findAllForTenant(UUID organizationId) {
        return jdbc.query("select id, name from projects where organization_id = ? order by name, id",
                (row, number) -> new ProjectService.ProjectResponse(row.getObject("id", UUID.class), row.getString("name")),
                organizationId);
    }

    public void insert(UUID id, UUID organizationId, String name) {
        jdbc.update("insert into projects (id, organization_id, name) values (?, ?, ?)", id, organizationId, name);
    }
}
