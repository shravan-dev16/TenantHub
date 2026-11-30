package com.tenanthub.organization.application;

import com.tenanthub.common.exception.ResourceNotFoundException;
import com.tenanthub.organization.api.OrganizationSummaryResponse;
import com.tenanthub.organization.api.TenantContextResponse;
import com.tenanthub.organization.domain.Membership;
import com.tenanthub.organization.domain.MembershipRepository;
import com.tenanthub.organization.domain.Organization;
import com.tenanthub.organization.domain.OrganizationRepository;
import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.organization.infrastructure.OrganizationMetadataCache;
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
    private final OrganizationMetadataCache metadataCache;

    public OrganizationAccessService(
            MembershipRepository membershipRepository,
            OrganizationRepository organizationRepository,
            PostgresRlsSessionContext postgresRlsSessionContext,
            TenantAuthorizationService tenantAuthorizationService,
            OrganizationMetadataCache metadataCache
    ) {
        this.membershipRepository = membershipRepository;
        this.organizationRepository = organizationRepository;
        this.postgresRlsSessionContext = postgresRlsSessionContext;
        this.tenantAuthorizationService = tenantAuthorizationService;
        this.metadataCache = metadataCache;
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
        if (!organizationRepository.existsById(tenantContext.organizationId())) {
            throw new ResourceNotFoundException("Current organization was not found");
        }
        var metadata = metadataCache.get(tenantContext.organizationId()).orElseGet(() -> {
            Organization organization = organizationRepository.findById(tenantContext.organizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Current organization was not found"));
            var loaded = new OrganizationMetadataCache.Metadata(organization.getName(), organization.getSlug());
            metadataCache.put(organization.getId(), loaded);
            return loaded;
        });
        return new TenantContextResponse(
                tenantContext.userId(),
                tenantContext.organizationId(),
                metadata.name(),
                metadata.slug(),
                tenantContext.role()
        );
    }
}
