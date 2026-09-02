package com.tenanthub.organization.domain;

import com.tenanthub.organization.application.OrganizationMembershipSummary;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {

    @Query("""
            select m
            from Membership m
            where m.user.id = :userId
              and m.organization.id = :organizationId
              and m.active = true
            """)
    Optional<Membership> findActiveMembership(UUID userId, UUID organizationId);

    @Query("""
            select new com.tenanthub.organization.application.OrganizationMembershipSummary(
                m.organization.id,
                m.organization.name,
                m.organization.slug,
                m.role
            )
            from Membership m
            where m.user.id = :userId
              and m.active = true
            order by lower(m.organization.name)
            """)
    List<OrganizationMembershipSummary> findOrganizationSummaries(UUID userId);
}
