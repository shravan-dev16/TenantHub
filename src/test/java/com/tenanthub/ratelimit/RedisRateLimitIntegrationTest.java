package com.tenanthub.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.tenanthub.auth.application.AuthenticatedUser;
import com.tenanthub.tenant.application.TenantContextHolder;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@EnabledIfEnvironmentVariable(named = "TENANTHUB_TEST_REDIS_PORT", matches = "[0-9]+")
class RedisRateLimitIntegrationTest {
    @Test
    void concurrentInstancesShareAnAtomicExpiringLimit() throws Exception {
        int port = Integer.parseInt(System.getenv("TENANTHUB_TEST_REDIS_PORT"));
        var factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", port));
        factory.afterPropertiesSet();
        factory.start();
        var redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
        UUID userId = UUID.randomUUID();
        String redisKey = "tenanthub:rate:" + userId + ":none";
        try {
            var first = new RateLimitFilter(redis, new TenantContextHolder(), true, 5);
            var second = new RateLimitFilter(redis, new TenantContextHolder(), true, 5);
            var start = new CountDownLatch(1);
            try (var executor = Executors.newFixedThreadPool(12)) {
                var results = new ArrayList<java.util.concurrent.Future<Integer>>();
                for (int i = 0; i < 12; i++) {
                    RateLimitFilter filter = i % 2 == 0 ? first : second;
                    results.add(executor.submit(() -> {
                        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                                new AuthenticatedUser(userId, "test@example.com"), null));
                        try {
                            start.await();
                            var response = new MockHttpServletResponse();
                            filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/projects"), response, new MockFilterChain());
                            return response.getStatus();
                        } finally {
                            SecurityContextHolder.clearContext();
                        }
                    }));
                }
                start.countDown();
                int accepted = 0;
                for (var result : results) {
                    int status = result.get(15, TimeUnit.SECONDS);
                    assertThat(status).isIn(200, 429);
                    if (status == 200) accepted++;
                }
                assertThat(accepted).isEqualTo(5);
            }
            assertThat(redis.opsForValue().get(redisKey)).isEqualTo("12");
            assertThat(redis.getExpire(redisKey)).isBetween(1L, 60L);
        } finally {
            redis.delete(redisKey);
            factory.destroy();
        }
    }
}
