package com.tenanthub.tenant.application;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

@Component
public class PostgresRlsSessionContext {

    private final EntityManager entityManager;

    public PostgresRlsSessionContext(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public void applyAuthenticatedUserScope(java.util.UUID userId) {
        setConfig("app.current_user_id", userId.toString());
        setConfig("app.current_organization_id", "");
    }

    public void applyTenantScope(TenantContext tenantContext) {
        setConfig("app.current_user_id", tenantContext.userId().toString());
        setConfig("app.current_organization_id", tenantContext.organizationId().toString());
    }

    public void applyRegistrationScope(java.util.UUID userId, java.util.UUID organizationId) {
        setConfig("app.current_user_id", userId.toString());
        setConfig("app.current_organization_id", organizationId.toString());
    }

    private void setConfig(String key, String value) {
        entityManager.createNativeQuery("select set_config(:key, :value, true)")
                .setParameter("key", key)
                .setParameter("value", value)
                .getSingleResult();
    }
}
