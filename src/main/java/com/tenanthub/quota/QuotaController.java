package com.tenanthub.quota;

import com.tenanthub.tenant.api.RequireTenantContext;
import com.tenanthub.tenant.application.TenantContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/quotas")
@RequireTenantContext
public class QuotaController {
    private final QuotaService quotas;
    private final TenantContextHolder context;

    public QuotaController(QuotaService quotas, TenantContextHolder context) {
        this.quotas = quotas;
        this.context = context;
    }

    @GetMapping("/projects")
    public QuotaService.ProjectQuota projects() { return quotas.getProjectQuota(context.requireCurrent()); }
}
