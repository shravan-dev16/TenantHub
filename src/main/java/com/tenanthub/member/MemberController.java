package com.tenanthub.member;

import com.tenanthub.organization.domain.OrganizationRole;
import com.tenanthub.tenant.api.RequireTenantContext;
import com.tenanthub.tenant.application.TenantContextHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/members")
@RequireTenantContext
public class MemberController {
    private final MemberService members;
    private final TenantContextHolder context;

    public MemberController(MemberService members, TenantContextHolder context) {
        this.members = members;
        this.context = context;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MemberService.MemberResponse add(@Valid @RequestBody AddMemberRequest request) {
        return members.add(context.requireCurrent(), request.userId(), request.role());
    }

    @GetMapping
    public List<MemberService.MemberResponse> list() { return members.list(context.requireCurrent()); }

    @DeleteMapping("/{membershipId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID membershipId) { members.remove(context.requireCurrent(), membershipId); }

    @PatchMapping("/{membershipId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable UUID membershipId, @Valid @RequestBody UpdateMemberRequest request) {
        members.update(context.requireCurrent(), membershipId, request.role(), request.active());
    }

    public record AddMemberRequest(@NotNull UUID userId, @NotNull OrganizationRole role) {}
    public record UpdateMemberRequest(@NotNull OrganizationRole role, @NotNull Boolean active) {}
}
