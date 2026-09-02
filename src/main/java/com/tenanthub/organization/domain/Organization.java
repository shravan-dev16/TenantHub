package com.tenanthub.organization.domain;

import com.tenanthub.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "organizations")
public class Organization extends BaseEntity {

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, unique = true, length = 80)
    private String slug;

    @Column(nullable = false, updatable = false)
    private UUID createdByUserId;

    protected Organization() {
    }

    public Organization(String name, String slug, UUID createdByUserId) {
        this.name = name;
        this.slug = slug;
        this.createdByUserId = createdByUserId;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }
}
