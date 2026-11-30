package com.tenanthub.organization.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@EnabledIfEnvironmentVariable(named = "TENANTHUB_TEST_REDIS_PORT", matches = "[0-9]+")
class OrganizationMetadataCacheIntegrationTest {
    @Test
    void metadataIsTenantKeyedSharedAndExpires() {
        var factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", Integer.parseInt(System.getenv("TENANTHUB_TEST_REDIS_PORT"))));
        factory.afterPropertiesSet();
        factory.start();
        var redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        String key = "tenanthub:organization-metadata:v1:" + first;
        try {
            var cache1 = new OrganizationMetadataCache(redis, true);
            var cache2 = new OrganizationMetadataCache(redis, true);
            var metadata = new OrganizationMetadataCache.Metadata("Acme & Sons", "acme-123");
            cache1.put(first, metadata);
            assertThat(cache2.get(first)).contains(metadata);
            assertThat(cache2.get(second)).isEmpty();
            assertThat(redis.getExpire(key)).isBetween(1L, 60L);
        } finally {
            redis.delete(key);
            factory.destroy();
        }
    }
}
