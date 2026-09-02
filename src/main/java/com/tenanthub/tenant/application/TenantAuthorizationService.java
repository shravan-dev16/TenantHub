package com.tenanthub.tenant.application;

import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.tenant.exception.TenantAccessDeniedException;
import org.springframework.stereotype.Service;

@Service
public class TenantAuthorizationService {

    public void requireAtLeast(TenantContext tenantContext, OrganizationRole requiredRole) {
        if (!tenantContext.role().atLeast(requiredRole)) {
            throw new TenantAccessDeniedException(
                    "Current organization role does not have permission for this operation"
            );
        }
    }
}
