package com.tenanthub.apikey;

import com.tenanthub.auth.application.AuthenticatedUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {
    private final ApiKeyService keys;

    public ApiKeyAuthenticationFilter(ApiKeyService keys) { this.keys = keys; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getHeader("X-API-Key");
        if (key == null) {
            chain.doFilter(request, response);
            return;
        }
        if (request.getHeader("Authorization") != null || !"GET".equals(request.getMethod())
                || !request.getRequestURI().matches("/api/v1/projects(?:/[0-9a-fA-F-]{36}/tasks)?")) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        String[] parts = key.split("_", 4);
        UUID userId;
        UUID organizationId;
        try {
            if (parts.length != 4 || !"thk".equals(parts[0]) || !parts[3].matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException();
            userId = UUID.fromString(parts[1]);
            organizationId = UUID.fromString(parts[2]);
        } catch (IllegalArgumentException ex) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        if (!organizationId.toString().equals(request.getHeader("X-Organization-Id")) || !keys.verify(userId, organizationId, key)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        var authentication = new UsernamePasswordAuthenticationToken(new AuthenticatedUser(userId, ""), null, List.of());
        SecurityContextHolder.getContext().setAuthentication(authentication);
        chain.doFilter(request, response);
    }
}
