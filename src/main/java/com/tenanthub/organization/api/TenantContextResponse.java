package com.tenanthub.organization.api;

import com.tenanthub.organization.domain.OrganizationRole;
import java.util.UUID;

public record TenantContextResponse(
        UUID userId,
        UUID organizationId,
        String organizationName,
        String organizationSlug,
        OrganizationRole role
) {
}
