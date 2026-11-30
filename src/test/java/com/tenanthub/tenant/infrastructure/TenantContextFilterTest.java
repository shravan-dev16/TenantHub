package com.tenanthub.tenant.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doAnswer;

import com.tenanthub.auth.application.AuthenticatedUser;
import com.tenanthub.organization.application.OrganizationAccessService;
import com.tenanthub.organization.domain.Membership;
import com.tenanthub.organization.domain.Organization;
import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.identity.domain.UserEntity;
import com.tenanthub.tenant.application.TenantContextHolder;
import jakarta.servlet.FilterChain;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerExceptionResolver;

@ExtendWith(MockitoExtension.class)
class TenantContextFilterTest {

    @Mock
    private OrganizationAccessService organizationAccessService;

    @Mock
    private HandlerExceptionResolver handlerExceptionResolver;

    @Mock
    private FilterChain filterChain;

    private final TenantContextHolder tenantContextHolder = new TenantContextHolder();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        tenantContextHolder.clear();
    }

    @Test
    void clearsTenantContextAfterRequestCompletes() throws Exception {
        UserEntity user = new UserEntity("alice@example.com", "Alice", "hashed");
        Organization organization = new Organization("Acme", "acme", user.getId());
        Membership membership = new Membership(user, organization, OrganizationRole.OWNER);
        UUID organizationId = organization.getId();

        when(organizationAccessService.resolveMembership(user.getId(), organizationId)).thenReturn(membership);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new AuthenticatedUser(user.getId(), user.getEmail()),
                        null
                )
        );

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(TenantHeaderNames.ORGANIZATION_ID, organizationId.toString());
        MockHttpServletResponse response = new MockHttpServletResponse();

        TenantContextFilter filter = new TenantContextFilter(
                organizationAccessService,
                tenantContextHolder,
                handlerExceptionResolver
        );

        filter.doFilterInternal(request, response, filterChain);

        assertThat(tenantContextHolder.getCurrent())
                .as("tenant context must not remain attached to the request thread after completion")
                .isEmpty();
    }

    @Test
    void skipsResolutionWhenTenantHeaderIsMissing() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new AuthenticatedUser(UUID.randomUUID(), "alice@example.com"),
                        null
                )
        );

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        TenantContextFilter filter = new TenantContextFilter(
                organizationAccessService,
                tenantContextHolder,
                handlerExceptionResolver
        );

        filter.doFilterInternal(request, response, filterChain);

        verify(organizationAccessService, never()).resolveMembership(any(), any());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void clearsTenantAndPropagatesDownstreamFailure() throws Exception {
        UserEntity user = new UserEntity("alice@example.com", "Alice", "hashed");
        Organization organization = new Organization("Acme", "acme", user.getId());
        Membership membership = new Membership(user, organization, OrganizationRole.OWNER);
        when(organizationAccessService.resolveMembership(user.getId(), organization.getId())).thenReturn(membership);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(user.getId(), user.getEmail()), null));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(TenantHeaderNames.ORGANIZATION_ID, organization.getId().toString());
        var response = new MockHttpServletResponse();
        doAnswer(invocation -> {
            assertThat(tenantContextHolder.requireCurrent().organizationId()).isEqualTo(organization.getId());
            throw new IllegalStateException("downstream failure");
        }).when(filterChain).doFilter(request, response);
        var filter = new TenantContextFilter(organizationAccessService, tenantContextHolder, handlerExceptionResolver);
        assertThatThrownBy(() -> filter.doFilterInternal(request, response, filterChain))
                .isInstanceOf(IllegalStateException.class).hasMessage("downstream failure");
        assertThat(tenantContextHolder.getCurrent()).isEmpty();
        verify(handlerExceptionResolver, never()).resolveException(any(), any(), any(), any());
    }
}
