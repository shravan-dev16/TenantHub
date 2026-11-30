package com.tenanthub.tenant.infrastructure;

import com.tenanthub.auth.application.AuthenticatedUser;
import com.tenanthub.organization.application.OrganizationAccessService;
import com.tenanthub.organization.domain.Membership;
import com.tenanthub.tenant.application.TenantContext;
import com.tenanthub.tenant.application.TenantContextHolder;
import com.tenanthub.tenant.exception.InvalidTenantHeaderException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Component
public class TenantContextFilter extends OncePerRequestFilter {

    private final OrganizationAccessService organizationAccessService;
    private final TenantContextHolder tenantContextHolder;
    private final HandlerExceptionResolver handlerExceptionResolver;

    public TenantContextFilter(
            OrganizationAccessService organizationAccessService,
            TenantContextHolder tenantContextHolder,
            HandlerExceptionResolver handlerExceptionResolver
    ) {
        this.organizationAccessService = organizationAccessService;
        this.tenantContextHolder = tenantContextHolder;
        this.handlerExceptionResolver = handlerExceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser authenticatedUser)) {
                filterChain.doFilter(request, response);
                return;
            }

            String organizationHeader = request.getHeader(TenantHeaderNames.ORGANIZATION_ID);
            if (organizationHeader == null || organizationHeader.isBlank()) {
                filterChain.doFilter(request, response);
                return;
            }

            try {
                UUID organizationId = parseOrganizationId(organizationHeader);
                Membership membership = organizationAccessService.resolveMembership(
                        authenticatedUser.userId(),
                        organizationId
                );
                tenantContextHolder.setCurrent(new TenantContext(
                        authenticatedUser.userId(),
                        organizationId,
                        membership.getId(),
                        membership.getRole()
                ));
            } catch (RuntimeException exception) {
                if (handlerExceptionResolver.resolveException(request, response, null, exception) == null) throw exception;
                return;
            }
            filterChain.doFilter(request, response);
        } finally {
            tenantContextHolder.clear();
        }
    }

    private UUID parseOrganizationId(String organizationHeader) {
        try {
            return UUID.fromString(organizationHeader);
        } catch (IllegalArgumentException exception) {
            throw new InvalidTenantHeaderException(
                    TenantHeaderNames.ORGANIZATION_ID + " must be a valid UUID"
            );
        }
    }
}
