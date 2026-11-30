package com.tenanthub.apikey;

import com.tenanthub.tenant.api.RequireTenantContext;
import com.tenanthub.tenant.application.TenantContextHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/api-keys")
@RequireTenantContext
public class ApiKeyController {
    private final ApiKeyService keys;
    private final TenantContextHolder context;

    public ApiKeyController(ApiKeyService keys, TenantContextHolder context) {
        this.keys = keys;
        this.context = context;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiKeyService.CreatedKey create(@Valid @RequestBody CreateKey request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return keys.create(context.requireCurrent(), request.name());
    }

    @GetMapping
    public List<ApiKeyService.KeyMetadata> list() { return keys.list(context.requireCurrent()); }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID id) { keys.revoke(context.requireCurrent(), id); }

    public record CreateKey(@NotBlank @Size(max = 120) String name) {}
}
