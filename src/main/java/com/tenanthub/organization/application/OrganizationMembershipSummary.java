package com.tenanthub.organization.application;

import com.tenanthub.organization.domain.OrganizationRole;
import java.util.UUID;

public record OrganizationMembershipSummary(
        UUID organizationId,
        String organizationName,
        String organizationSlug,
        OrganizationRole role
) {
}
