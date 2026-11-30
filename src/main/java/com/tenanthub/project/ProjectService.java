package com.tenanthub.project;

import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.audit.AuditService;
import com.tenanthub.quota.QuotaService;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import com.tenanthub.tenant.application.TenantAuthorizationService;
import com.tenanthub.tenant.application.TenantContext;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {
    private final ProjectRepository projects;
    private final PostgresRlsSessionContext rls;
    private final TenantAuthorizationService authorization;
    private final AuditService audit;
    private final QuotaService quotas;

    public ProjectService(ProjectRepository projects, PostgresRlsSessionContext rls, TenantAuthorizationService authorization, AuditService audit, QuotaService quotas) {
        this.projects = projects;
        this.rls = rls;
        this.authorization = authorization;
        this.audit = audit;
        this.quotas = quotas;
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> list(TenantContext context) {
        authorization.requireAtLeast(context, OrganizationRole.MEMBER);
        rls.applyTenantScope(context);
        return projects.findAllForTenant(context.organizationId());
    }

    @Transactional
    public ProjectResponse create(TenantContext context, String name) {
        authorization.requireAtLeast(context, OrganizationRole.ADMIN);
        rls.applyTenantScope(context);
        quotas.requireProjectCapacity(context);
        UUID id = UUID.randomUUID();
        projects.insert(id, context.organizationId(), name.trim());
        audit.record(context, "PROJECT_CREATED", id);
        return new ProjectResponse(id, name.trim());
    }

    public record ProjectResponse(UUID id, String name) {}
}
