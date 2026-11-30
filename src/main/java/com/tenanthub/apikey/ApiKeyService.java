package com.tenanthub.apikey;

import com.tenanthub.audit.AuditService;
import com.tenanthub.common.exception.ResourceNotFoundException;
import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import com.tenanthub.tenant.application.TenantAuthorizationService;
import com.tenanthub.tenant.application.TenantContext;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiKeyService {
    private final JdbcTemplate jdbc;
    private final PostgresRlsSessionContext rls;
    private final TenantAuthorizationService authorization;
    private final AuditService audit;
    private final SecureRandom random = new SecureRandom();

    public ApiKeyService(JdbcTemplate jdbc, PostgresRlsSessionContext rls, TenantAuthorizationService authorization, AuditService audit) {
        this.jdbc = jdbc;
        this.rls = rls;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional
    public CreatedKey create(TenantContext context, String name) {
        scope(context);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String secret = "thk_" + context.userId() + "_" + context.organizationId() + "_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        UUID id = UUID.randomUUID();
        jdbc.update("insert into api_keys (id, organization_id, name, key_hash, created_by_user_id) values (?, ?, ?, ?, ?)",
                id, context.organizationId(), name.trim(), hash(secret), context.userId());
        audit.record(context, "API_KEY_CREATED", id);
        return new CreatedKey(id, name.trim(), secret);
    }

    @Transactional(readOnly = true)
    public List<KeyMetadata> list(TenantContext context) {
        scope(context);
        return jdbc.query("select id, name, created_at, revoked_at from api_keys where organization_id = ? order by created_at desc, id",
                (row, n) -> new KeyMetadata(row.getObject("id", UUID.class), row.getString("name"),
                        row.getTimestamp("created_at").toInstant(), row.getTimestamp("revoked_at") == null ? null : row.getTimestamp("revoked_at").toInstant()),
                context.organizationId());
    }

    @Transactional
    public void revoke(TenantContext context, UUID id) {
        scope(context);
        int changed = jdbc.update("update api_keys set revoked_at = now() where organization_id = ? and id = ? and revoked_at is null", context.organizationId(), id);
        if (changed == 0) throw new ResourceNotFoundException("Active API key not found");
        audit.record(context, "API_KEY_REVOKED", id);
    }

    @Transactional(readOnly = true)
    public boolean verify(UUID userId, UUID organizationId, String secret) {
        rls.applyRegistrationScope(userId, organizationId);
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from api_keys where organization_id = ? and created_by_user_id = ? and key_hash = ? and revoked_at is null)",
                Boolean.class, organizationId, userId, hash(secret)));
    }

    private void scope(TenantContext context) {
        authorization.requireAtLeast(context, OrganizationRole.ADMIN);
        rls.applyTenantScope(context);
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public record CreatedKey(UUID id, String name, String secret) {}
    public record KeyMetadata(UUID id, String name, Instant createdAt, Instant revokedAt) {}
}
