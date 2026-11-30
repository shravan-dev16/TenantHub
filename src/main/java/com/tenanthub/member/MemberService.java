package com.tenanthub.member;

import com.tenanthub.common.exception.ConflictException;
import com.tenanthub.audit.AuditService;
import com.tenanthub.common.exception.ResourceNotFoundException;
import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import com.tenanthub.tenant.application.TenantAuthorizationService;
import com.tenanthub.tenant.application.TenantContext;
import java.util.UUID;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberService {
    private final MemberRepository members;
    private final PostgresRlsSessionContext rls;
    private final TenantAuthorizationService authorization;
    private final AuditService audit;

    public MemberService(MemberRepository members, PostgresRlsSessionContext rls, TenantAuthorizationService authorization, AuditService audit) {
        this.members = members;
        this.rls = rls;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional
    public MemberResponse add(TenantContext context, UUID userId, OrganizationRole role) {
        authorization.requireAtLeast(context, OrganizationRole.OWNER);
        if (role == OrganizationRole.OWNER) {
            throw new ConflictException("Owner role cannot be assigned through this operation");
        }
        rls.applyTenantScope(context);
        if (!members.userExists(userId)) {
            throw new ResourceNotFoundException("User not found");
        }
        UUID membershipId = UUID.randomUUID();
        try {
            members.add(membershipId, context.organizationId(), userId, role);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("User is already a member of this organization");
        }
        audit.record(context, "MEMBER_ADDED", membershipId);
        return new MemberResponse(membershipId, userId, role, true);
    }

    @Transactional(readOnly = true)
    public List<MemberResponse> list(TenantContext context) {
        authorization.requireAtLeast(context, OrganizationRole.ADMIN);
        rls.applyTenantScope(context);
        return members.list(context.organizationId());
    }

    @Transactional
    public void remove(TenantContext context, UUID membershipId) {
        authorization.requireAtLeast(context, OrganizationRole.OWNER);
        rls.applyTenantScope(context);
        if (members.deactivate(context.organizationId(), membershipId) == 0) {
            throw new ResourceNotFoundException("Active removable membership not found");
        }
        audit.record(context, "MEMBER_REMOVED", membershipId);
    }

    @Transactional
    public void update(TenantContext context, UUID membershipId, OrganizationRole role, boolean active) {
        authorization.requireAtLeast(context, OrganizationRole.OWNER);
        if (role == OrganizationRole.OWNER) throw new ConflictException("Owner role cannot be assigned through this operation");
        rls.applyTenantScope(context);
        if (members.update(context.organizationId(), membershipId, role, active) == 0) {
            throw new ResourceNotFoundException("Removable membership not found");
        }
        audit.record(context, "MEMBER_UPDATED", membershipId);
    }

    public record MemberResponse(UUID membershipId, UUID userId, OrganizationRole role, boolean active) {}
}
