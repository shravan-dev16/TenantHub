package com.tenanthub.project;

import com.tenanthub.tenant.api.RequireTenantContext;
import com.tenanthub.tenant.application.TenantContextHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects")
@RequireTenantContext
public class ProjectController {
    private final ProjectService service;
    private final TenantContextHolder context;

    public ProjectController(ProjectService service, TenantContextHolder context) {
        this.service = service;
        this.context = context;
    }

    @GetMapping
    public List<ProjectService.ProjectResponse> list() {
        return service.list(context.requireCurrent());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectService.ProjectResponse create(@Valid @RequestBody CreateProjectRequest request) {
        return service.create(context.requireCurrent(), request.name());
    }

    public record CreateProjectRequest(@NotBlank @Size(max = 120) String name) {}
}
