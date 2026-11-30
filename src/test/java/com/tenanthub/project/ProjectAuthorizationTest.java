package com.tenanthub.project;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.audit.AuditService;
import com.tenanthub.quota.QuotaService;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import com.tenanthub.tenant.application.TenantAuthorizationService;
import com.tenanthub.tenant.application.TenantContext;
import com.tenanthub.tenant.exception.TenantAccessDeniedException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProjectAuthorizationTest {
    private final ProjectRepository repository = mock(ProjectRepository.class);
    private final PostgresRlsSessionContext rls = mock(PostgresRlsSessionContext.class);
    private final ProjectService service = new ProjectService(repository, rls, new TenantAuthorizationService(), mock(AuditService.class), mock(QuotaService.class));

    @Test
    void memberCannotCreateProject() {
        var context = context(OrganizationRole.MEMBER);
        assertThatThrownBy(() -> service.create(context, "Project"))
                .isInstanceOf(TenantAccessDeniedException.class);
        verifyNoInteractions(repository, rls);
    }

    @Test
    void adminCanCreateProjectForCurrentTenant() {
        var context = context(OrganizationRole.ADMIN);
        service.create(context, "Project");
        verify(rls).applyTenantScope(context);
        verify(repository).insert(any(UUID.class), eq(context.organizationId()), eq("Project"));
    }

    private TenantContext context(OrganizationRole role) {
        return new TenantContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), role);
    }
}
