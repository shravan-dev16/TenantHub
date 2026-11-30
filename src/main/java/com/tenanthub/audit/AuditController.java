package com.tenanthub.audit;

import com.tenanthub.tenant.api.RequireTenantContext;
import com.tenanthub.tenant.application.TenantContextHolder;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-events")
@RequireTenantContext
public class AuditController {
    private final AuditService audit;
    private final TenantContextHolder context;

    public AuditController(AuditService audit, TenantContextHolder context) {
        this.audit = audit;
        this.context = context;
    }

    @GetMapping
    public List<AuditService.AuditEvent> list() {
        return audit.list(context.requireCurrent());
    }
}
