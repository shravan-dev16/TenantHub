package com.tenanthub.task;

import com.tenanthub.common.exception.ResourceNotFoundException;
import com.tenanthub.audit.AuditService;
import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import com.tenanthub.tenant.application.TenantAuthorizationService;
import com.tenanthub.tenant.application.TenantContext;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {
    private final TaskRepository tasks;
    private final PostgresRlsSessionContext rls;
    private final TenantAuthorizationService authorization;
    private final AuditService audit;

    public TaskService(TaskRepository tasks, PostgresRlsSessionContext rls, TenantAuthorizationService authorization, AuditService audit) {
        this.tasks = tasks;
        this.rls = rls;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> list(TenantContext context, UUID projectId) {
        scope(context);
        requireProject(context, projectId);
        return tasks.findByProject(context.organizationId(), projectId);
    }

    @Transactional
    public TaskResponse create(TenantContext context, UUID projectId, String title) {
        scope(context);
        requireProject(context, projectId);
        UUID id = UUID.randomUUID();
        tasks.insert(id, context.organizationId(), projectId, title.trim());
        audit.record(context, "TASK_CREATED", id);
        return new TaskResponse(id, projectId, title.trim(), "TODO");
    }

    @Transactional
    public void updateStatus(TenantContext context, UUID projectId, UUID taskId, Status status) {
        scope(context);
        if (tasks.updateStatus(context.organizationId(), projectId, taskId, status.name()) == 0) {
            throw new ResourceNotFoundException("Task not found");
        }
        audit.record(context, "TASK_STATUS_CHANGED", taskId);
    }

    private void scope(TenantContext context) {
        authorization.requireAtLeast(context, OrganizationRole.MEMBER);
        rls.applyTenantScope(context);
    }

    private void requireProject(TenantContext context, UUID projectId) {
        if (!tasks.projectExists(context.organizationId(), projectId)) {
            throw new ResourceNotFoundException("Project not found");
        }
    }

    public enum Status { TODO, IN_PROGRESS, DONE }
    public record TaskResponse(UUID id, UUID projectId, String title, String status) {}
}
