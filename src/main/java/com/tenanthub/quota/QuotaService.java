package com.tenanthub.quota;

import com.tenanthub.common.exception.ConflictException;
import com.tenanthub.tenant.application.TenantContext;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import com.tenanthub.tenant.application.TenantAuthorizationService;
import com.tenanthub.organization.domain.OrganizationRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuotaService {
    private final JdbcTemplate jdbc;
    private final int projectLimit;
    private final PostgresRlsSessionContext rls;
    private final TenantAuthorizationService authorization;

    public QuotaService(JdbcTemplate jdbc, @Value("${tenanthub.quotas.projects-per-organization:10}") int projectLimit,
            PostgresRlsSessionContext rls, TenantAuthorizationService authorization) {
        if (projectLimit < 1) {
            throw new IllegalArgumentException("Project quota must be positive");
        }
        this.jdbc = jdbc;
        this.projectLimit = projectLimit;
        this.rls = rls;
        this.authorization = authorization;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireProjectCapacity(TenantContext context) {
        jdbc.query("select pg_advisory_xact_lock(hashtextextended(?, 0))", rs -> {},
                "tenanthub:project-quota:" + context.organizationId());
        Long count = jdbc.queryForObject("select count(*) from projects where organization_id = ?", Long.class, context.organizationId());
        if (count == null || count >= projectLimit) {
            throw new ConflictException("Organization project quota reached");
        }
    }

    @Transactional(readOnly = true)
    public ProjectQuota getProjectQuota(TenantContext context) {
        authorization.requireAtLeast(context, OrganizationRole.MEMBER);
        rls.applyTenantScope(context);
        Long count = jdbc.queryForObject("select count(*) from projects where organization_id = ?", Long.class, context.organizationId());
        if (count == null) throw new IllegalStateException("Project count unavailable");
        return new ProjectQuota(count, projectLimit);
    }

    public record ProjectQuota(long used, int limit) {}
}
