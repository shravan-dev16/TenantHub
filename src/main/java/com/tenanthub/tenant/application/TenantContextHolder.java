package com.tenanthub.tenant.application;

import com.tenanthub.tenant.exception.TenantContextMissingException;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class TenantContextHolder {

    private final ThreadLocal<TenantContext> currentTenant = new ThreadLocal<>();

    public void setCurrent(TenantContext tenantContext) {
        currentTenant.set(tenantContext);
    }

    public TenantContext requireCurrent() {
        TenantContext tenantContext = currentTenant.get();
        if (tenantContext == null) {
            throw new TenantContextMissingException("This endpoint requires an organization context");
        }
        return tenantContext;
    }

    public Optional<TenantContext> getCurrent() {
        return Optional.ofNullable(currentTenant.get());
    }

    public void clear() {
        currentTenant.remove();
    }
}
