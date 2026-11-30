package com.tenanthub.ratelimit;

import com.tenanthub.auth.application.AuthenticatedUser;
import com.tenanthub.tenant.application.TenantContextHolder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RateLimitFilter extends OncePerRequestFilter {
    static final DefaultRedisScript<Long> INCREMENT = new DefaultRedisScript<>(
            "local n = redis.call('INCR', KEYS[1]); if n == 1 then redis.call('EXPIRE', KEYS[1], 60) end; return n", Long.class);
    private final StringRedisTemplate redis;
    private final TenantContextHolder tenantContext;
    private final boolean enabled;
    private final int limit;

    public RateLimitFilter(StringRedisTemplate redis, TenantContextHolder tenantContext,
            @Value("${tenanthub.rate-limit.enabled:true}") boolean enabled,
            @Value("${tenanthub.rate-limit.requests-per-minute:120}") int limit) {
        if (limit < 1) throw new IllegalArgumentException("Rate limit must be positive");
        this.redis = redis;
        this.tenantContext = tenantContext;
        this.enabled = enabled;
        this.limit = limit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!enabled) {
            chain.doFilter(request, response);
            return;
        }
        String key;
        int requestLimit;
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            String tenant = tenantContext.getCurrent().map(context -> context.organizationId().toString()).orElse("none");
            key = "tenanthub:rate:" + user.userId() + ":" + tenant;
            requestLimit = limit;
        } else {
            chain.doFilter(request, response);
            return;
        }
        Long count;
        try {
            count = redis.execute(INCREMENT, List.of(key));
        } catch (org.springframework.dao.DataAccessException ex) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Rate limiter unavailable");
            return;
        }
        if (count == null) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Rate limiter unavailable");
        } else if (count > requestLimit) {
            response.setHeader("Retry-After", "60");
            response.sendError(429, "Rate limit exceeded");
        } else {
            chain.doFilter(request, response);
        }
    }
}
