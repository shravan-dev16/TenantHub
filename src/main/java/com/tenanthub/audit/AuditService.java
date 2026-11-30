package com.tenanthub.audit;

import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import com.tenanthub.tenant.application.TenantAuthorizationService;
import com.tenanthub.tenant.application.TenantContext;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private final JdbcTemplate jdbc;
    private final PostgresRlsSessionContext rls;
    private final TenantAuthorizationService authorization;

    public AuditService(JdbcTemplate jdbc, PostgresRlsSessionContext rls, TenantAuthorizationService authorization) {
        this.jdbc = jdbc;
        this.rls = rls;
        this.authorization = authorization;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(TenantContext context, String action, UUID resourceId) {
        jdbc.update("insert into audit_events (id, organization_id, actor_user_id, action, resource_id) values (?, ?, ?, ?, ?)",
                UUID.randomUUID(), context.organizationId(), context.userId(), action, resourceId);
    }

    @Transactional(readOnly = true)
    public List<AuditEvent> list(TenantContext context) {
        authorization.requireAtLeast(context, OrganizationRole.ADMIN);
        rls.applyTenantScope(context);
        return jdbc.query("select id, actor_user_id, action, resource_id, created_at from audit_events where organization_id = ? order by created_at desc, id desc limit 100",
                (row, n) -> new AuditEvent(row.getObject("id", UUID.class), row.getObject("actor_user_id", UUID.class),
                        row.getString("action"), row.getObject("resource_id", UUID.class), row.getTimestamp("created_at").toInstant()),
                context.organizationId());
    }

    public record AuditEvent(UUID id, UUID actorUserId, String action, UUID resourceId, Instant createdAt) {}
}
