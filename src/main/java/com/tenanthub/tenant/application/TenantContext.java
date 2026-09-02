package com.tenanthub.tenant.application;

import com.tenanthub.organization.domain.OrganizationRole;
import java.util.UUID;

public record TenantContext(
        UUID userId,
        UUID organizationId,
        UUID membershipId,
        OrganizationRole role
) {
}
