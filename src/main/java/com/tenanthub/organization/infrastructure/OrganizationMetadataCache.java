package com.tenanthub.organization.infrastructure;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class OrganizationMetadataCache {
    private final StringRedisTemplate redis;
    private final boolean enabled;

    public OrganizationMetadataCache(StringRedisTemplate redis, @Value("${tenanthub.cache.enabled:true}") boolean enabled) {
        this.redis = redis;
        this.enabled = enabled;
    }

    public Optional<Metadata> get(UUID organizationId) {
        if (!enabled) return Optional.empty();
        try {
            String value = redis.opsForValue().get(key(organizationId));
            if (value == null) return Optional.empty();
            String[] fields = value.split("\\.", -1);
            if (fields.length != 2) return Optional.empty();
            return Optional.of(new Metadata(decode(fields[0]), decode(fields[1])));
        } catch (DataAccessException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    public void put(UUID organizationId, Metadata metadata) {
        if (!enabled) return;
        try {
            redis.opsForValue().set(key(organizationId), encode(metadata.name()) + "." + encode(metadata.slug()), Duration.ofMinutes(1));
        } catch (DataAccessException exception) {
            // Metadata caching is optional; PostgreSQL remains the source of truth.
        }
    }

    private String key(UUID organizationId) { return "tenanthub:organization-metadata:v1:" + organizationId; }
    private String encode(String value) { return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8)); }
    private String decode(String value) { return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8); }

    public record Metadata(String name, String slug) {}
}
