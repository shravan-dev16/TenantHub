package com.tenanthub.identity.api;

import com.tenanthub.auth.application.AuthenticatedUser;
import com.tenanthub.organization.api.OrganizationSummaryResponse;
import com.tenanthub.organization.api.TenantContextResponse;
import com.tenanthub.organization.application.OrganizationAccessService;
import com.tenanthub.tenant.api.RequireTenantContext;
import com.tenanthub.tenant.application.TenantContextHolder;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CurrentUserController {

    private final OrganizationAccessService organizationAccessService;
    private final TenantContextHolder tenantContextHolder;

    public CurrentUserController(
            OrganizationAccessService organizationAccessService,
            TenantContextHolder tenantContextHolder
    ) {
        this.organizationAccessService = organizationAccessService;
        this.tenantContextHolder = tenantContextHolder;
    }

    @GetMapping("/me/organizations")
    public List<OrganizationSummaryResponse> listOrganizations(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser
    ) {
        return organizationAccessService.listOrganizationsForUser(authenticatedUser.userId());
    }

    @RequireTenantContext
    @GetMapping("/tenant/context")
    public TenantContextResponse getTenantContext() {
        return organizationAccessService.getCurrentTenantContext(tenantContextHolder.requireCurrent());
    }
}
