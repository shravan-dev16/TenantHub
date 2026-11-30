package com.tenanthub.task;

import com.tenanthub.tenant.api.RequireTenantContext;
import com.tenanthub.tenant.application.TenantContextHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/tasks")
@RequireTenantContext
public class TaskController {
    private final TaskService service;
    private final TenantContextHolder context;

    public TaskController(TaskService service, TenantContextHolder context) {
        this.service = service;
        this.context = context;
    }

    @GetMapping
    public List<TaskService.TaskResponse> list(@PathVariable UUID projectId) {
        return service.list(context.requireCurrent(), projectId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskService.TaskResponse create(@PathVariable UUID projectId, @Valid @RequestBody CreateTask request) {
        return service.create(context.requireCurrent(), projectId, request.title());
    }

    @PatchMapping("/{taskId}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable UUID projectId, @PathVariable UUID taskId, @Valid @RequestBody UpdateStatus request) {
        service.updateStatus(context.requireCurrent(), projectId, taskId, request.status());
    }

    public record CreateTask(@NotBlank @Size(max = 200) String title) {}
    public record UpdateStatus(@NotNull TaskService.Status status) {}
}
