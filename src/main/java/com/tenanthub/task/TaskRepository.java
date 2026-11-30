package com.tenanthub.task;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TaskRepository {
    private final JdbcTemplate jdbc;

    public TaskRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<TaskService.TaskResponse> findByProject(UUID organizationId, UUID projectId) {
        return jdbc.query("select id, project_id, title, status from tasks where organization_id = ? and project_id = ? order by created_at, id",
                (row, n) -> new TaskService.TaskResponse(row.getObject("id", UUID.class),
                        row.getObject("project_id", UUID.class), row.getString("title"), row.getString("status")),
                organizationId, projectId);
    }

    public boolean projectExists(UUID organizationId, UUID projectId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from projects where organization_id = ? and id = ?)",
                Boolean.class, organizationId, projectId));
    }

    public void insert(UUID id, UUID organizationId, UUID projectId, String title) {
        jdbc.update("insert into tasks (id, organization_id, project_id, title) values (?, ?, ?, ?)",
                id, organizationId, projectId, title);
    }

    public int updateStatus(UUID organizationId, UUID projectId, UUID taskId, String status) {
        return jdbc.update("update tasks set status = ? where organization_id = ? and project_id = ? and id = ?",
                status, organizationId, projectId, taskId);
    }
}
