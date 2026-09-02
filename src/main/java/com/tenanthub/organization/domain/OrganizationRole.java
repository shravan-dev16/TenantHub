package com.tenanthub.organization.domain;

public enum OrganizationRole {
    MEMBER(1),
    ADMIN(2),
    OWNER(3);

    private final int rank;

    OrganizationRole(int rank) {
        this.rank = rank;
    }

    public boolean atLeast(OrganizationRole requiredRole) {
        return this.rank >= requiredRole.rank;
    }
}
