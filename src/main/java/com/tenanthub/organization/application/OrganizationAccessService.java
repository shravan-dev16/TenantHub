package com.tenanthub.organization.application;

import com.tenanthub.common.exception.ResourceNotFoundException;
import com.tenanthub.organization.api.OrganizationSummaryResponse;
import com.tenanthub.organization.api.TenantContextResponse;
import com.tenanthub.organization.domain.Membership;
import com.tenanthub.organization.domain.MembershipRepository;
import com.tenanthub.organization.domain.Organization;
import com.tenanthub.organization.domain.OrganizationRepository;
import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import com.tenanthub.tenant.application.TenantAuthorizationService;
import com.tenanthub.tenant.application.TenantContext;
import com.tenanthub.tenant.exception.TenantAccessDeniedException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationAccessService {

    private final MembershipRepository membershipRepository;
    private final OrganizationRepository organizationRepository;
    private final PostgresRlsSessionContext postgresRlsSessionContext;
    private final TenantAuthorizationService tenantAuthorizationService;

    public OrganizationAccessService(
            MembershipRepository membershipRepository,
            OrganizationRepository organizationRepository,
            PostgresRlsSessionContext postgresRlsSessionContext,
            TenantAuthorizationService tenantAuthorizationService
    ) {
        this.membershipRepository = membershipRepository;
        this.organizationRepository = organizationRepository;
        this.postgresRlsSessionContext = postgresRlsSessionContext;
        this.tenantAuthorizationService = tenantAuthorizationService;
    }

    @Transactional(readOnly = true)
    public List<OrganizationSummaryResponse> listOrganizationsForUser(UUID userId) {
        postgresRlsSessionContext.applyAuthenticatedUserScope(userId);
        return membershipRepository.findOrganizationSummaries(userId).stream()
                .map(summary -> new OrganizationSummaryResponse(
                        summary.organizationId(),
                        summary.organizationName(),
                        summary.organizationSlug(),
                        summary.role()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public Membership resolveMembership(UUID userId, UUID organizationId) {
        postgresRlsSessionContext.applyAuthenticatedUserScope(userId);
        return membershipRepository.findActiveMembership(userId, organizationId)
                .orElseThrow(() -> new TenantAccessDeniedException(
                        "Authenticated user does not belong to the requested organization"
                ));
    }

    @Transactional(readOnly = true)
    public TenantContextResponse getCurrentTenantContext(TenantContext tenantContext) {
        tenantAuthorizationService.requireAtLeast(tenantContext, OrganizationRole.MEMBER);
        postgresRlsSessionContext.applyTenantScope(tenantContext);
        Organization organization = organizationRepository.findById(tenantContext.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Current organization was not found"));
        return new TenantContextResponse(
                tenantContext.userId(),
                organization.getId(),
                organization.getName(),
                organization.getSlug(),
                tenantContext.role()
        );
    }
}
