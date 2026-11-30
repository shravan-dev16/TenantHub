package com.tenanthub.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.tenanthub.auth.application.AuthenticatedUser;
import com.tenanthub.tenant.application.TenantContextHolder;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class RateLimitFilterTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final RateLimitFilter filter = new RateLimitFilter(redis, new TenantContextHolder(), true, 2);

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void rejectsRequestsAboveLimit() throws Exception {
        authenticate();
        when(redis.execute(any(RedisScript.class), anyList())).thenReturn(3L);
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest(), response, new MockFilterChain());
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("60");
    }

    @Test
    void unavailableRedisFailsClosed() throws Exception {
        authenticate();
        when(redis.execute(any(RedisScript.class), anyList())).thenThrow(new DataAccessResourceFailureException("offline"));
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest(), response, new MockFilterChain());
        assertThat(response.getStatus()).isEqualTo(503);
    }

    @Test
    void unauthenticatedLoginIsLimitedByDirectPeer() throws Exception {
        when(redis.execute(any(RedisScript.class), anyList())).thenReturn(2L);
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("192.0.2.10");
        request.addHeader("X-Forwarded-For", "192.0.2.20");
        var response = new MockHttpServletResponse();
        new CredentialRateLimitFilter(redis, true, 1).doFilter(request, response, new MockFilterChain());
        assertThat(response.getStatus()).isEqualTo(429);
        verify(redis).execute(any(RedisScript.class), eq(java.util.List.of("tenanthub:rate:auth:192.0.2.10")));
    }

    @Test
    void apiKeyAttemptsAreLimitedBeforeCredentialVerification() throws Exception {
        when(redis.execute(any(RedisScript.class), anyList())).thenReturn(2L);
        var request = new MockHttpServletRequest("GET", "/api/v1/projects");
        request.setRemoteAddr("192.0.2.11");
        request.addHeader("X-API-Key", "invalid");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        new CredentialRateLimitFilter(redis, true, 1).doFilter(request, response, chain);
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(chain.getRequest()).isNull();
    }

    private void authenticate() {
        var user = new AuthenticatedUser(UUID.randomUUID(), "user@example.com");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
    }
}
