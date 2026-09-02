package com.tenanthub.tenant.infrastructure;

import com.tenanthub.tenant.api.RequireTenantContext;
import com.tenanthub.tenant.application.TenantContextHolder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class TenantContextInterceptor implements HandlerInterceptor {

    private final TenantContextHolder tenantContextHolder;

    public TenantContextInterceptor(TenantContextHolder tenantContextHolder) {
        this.tenantContextHolder = tenantContextHolder;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        boolean requiresTenantContext =
                AnnotatedElementUtils.hasAnnotation(handlerMethod.getMethod(), RequireTenantContext.class)
                        || AnnotatedElementUtils.hasAnnotation(handlerMethod.getBeanType(), RequireTenantContext.class);

        if (requiresTenantContext) {
            tenantContextHolder.requireCurrent();
        }
        return true;
    }
}
