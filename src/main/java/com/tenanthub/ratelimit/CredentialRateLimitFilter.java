package com.tenanthub.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class CredentialRateLimitFilter extends OncePerRequestFilter {
    private final StringRedisTemplate redis;
    private final boolean enabled;
    private final int limit;

    public CredentialRateLimitFilter(StringRedisTemplate redis,
            @Value("${tenanthub.rate-limit.enabled:true}") boolean enabled,
            @Value("${tenanthub.rate-limit.auth-requests-per-minute:20}") int limit) {
        if (limit < 1) throw new IllegalArgumentException("Credential rate limit must be positive");
        this.redis = redis;
        this.enabled = enabled;
        this.limit = limit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean credentialRequest = path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/register")
                || request.getHeader("X-API-Key") != null;
        if (!enabled || !credentialRequest) {
            chain.doFilter(request, response);
            return;
        }
        Long count;
        try {
            count = redis.execute(RateLimitFilter.INCREMENT, List.of("tenanthub:rate:auth:" + request.getRemoteAddr()));
        } catch (DataAccessException ex) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Rate limiter unavailable");
            return;
        }
        if (count == null) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Rate limiter unavailable");
        } else if (count > limit) {
            response.setHeader("Retry-After", "60");
            response.sendError(429, "Rate limit exceeded");
        } else {
            chain.doFilter(request, response);
        }
    }
}
