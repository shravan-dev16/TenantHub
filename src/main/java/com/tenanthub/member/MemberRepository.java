package com.tenanthub.member;

import com.tenanthub.organization.domain.OrganizationRole;
import java.util.UUID;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MemberRepository {
    private final JdbcTemplate jdbc;

    public MemberRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean userExists(UUID userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists (select 1 from users where id = ?)", Boolean.class, userId));
    }

    public void add(UUID id, UUID organizationId, UUID userId, OrganizationRole role) {
        jdbc.update("insert into memberships (id, organization_id, user_id, role, active, created_at, updated_at) values (?, ?, ?, cast(? as membership_role), true, now(), now())",
                id, organizationId, userId, role.name());
    }

    public List<MemberService.MemberResponse> list(UUID organizationId) {
        return jdbc.query("select id, user_id, role, active from memberships where organization_id = ? order by created_at, id",
                (row, n) -> new MemberService.MemberResponse(row.getObject("id", UUID.class), row.getObject("user_id", UUID.class),
                        OrganizationRole.valueOf(row.getString("role")), row.getBoolean("active")), organizationId);
    }

    public int deactivate(UUID organizationId, UUID membershipId) {
        return jdbc.update("update memberships set active = false, updated_at = now() where organization_id = ? and id = ? and active = true and role <> 'OWNER'",
                organizationId, membershipId);
    }

    public int update(UUID organizationId, UUID membershipId, OrganizationRole role, boolean active) {
        return jdbc.update("update memberships set role = cast(? as membership_role), active = ?, updated_at = now() where organization_id = ? and id = ? and role <> 'OWNER'",
                role.name(), active, organizationId, membershipId);
    }
}
