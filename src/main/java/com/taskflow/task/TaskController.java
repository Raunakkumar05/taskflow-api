package com.taskflow.task;

import com.taskflow.common.PageResponse;
import com.taskflow.common.Paging;
import com.taskflow.task.dto.TaskRequest;
import com.taskflow.task.dto.TaskResponse;
import com.taskflow.task.dto.TaskStatsResponse;
import com.taskflow.task.dto.TaskUpdateRequest;
import com.taskflow.user.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Tasks", description = "Create, filter and update tasks inside a project")
@SecurityRequirement(name = "bearerAuth")
public class TaskController {

    private final TaskService taskService;

    @PostMapping("/projects/{projectId}/tasks")
    @Operation(summary = "Create a task inside a project")
    public ResponseEntity<TaskResponse> create(@PathVariable Long projectId,
                                               @Valid @RequestBody TaskRequest request,
                                               @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taskService.create(projectId, request, currentUser));
    }

    @GetMapping("/projects/{projectId}/tasks")
    @Operation(summary = "List the tasks of a project with optional filters")
    public ResponseEntity<PageResponse<TaskResponse>> list(
            @PathVariable Long projectId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal User currentUser) {

        Paging.validate(pageable, List.of("createdAt", "updatedAt", "dueDate", "priority", "status", "title"));

        return ResponseEntity.ok(
                taskService.listByProject(projectId, status, priority, assigneeId, search, pageable, currentUser));
    }

    @GetMapping("/projects/{projectId}/tasks/stats")
    @Operation(summary = "Task counters for a project (todo / in progress / in review / done / overdue)")
    public ResponseEntity<TaskStatsResponse> stats(@PathVariable Long projectId,
                                                   @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(taskService.stats(projectId, currentUser));
    }

    @GetMapping("/tasks/mine")
    @Operation(summary = "Tasks assigned to the authenticated user")
    public ResponseEntity<PageResponse<TaskResponse>> myTasks(
            @RequestParam(required = false) TaskStatus status,
            @PageableDefault(size = 20, sort = "dueDate", direction = Sort.Direction.ASC) Pageable pageable,
            @AuthenticationPrincipal User currentUser) {

        Paging.validate(pageable, List.of("createdAt", "updatedAt", "dueDate", "priority", "status", "title"));

        return ResponseEntity.ok(taskService.myTasks(status, pageable, currentUser));
    }

    @GetMapping("/tasks/{id}")
    @Operation(summary = "Get a single task")
    public ResponseEntity<TaskResponse> get(@PathVariable Long id,
                                            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(taskService.get(id, currentUser));
    }

    @PutMapping("/tasks/{id}")
    @Operation(summary = "Replace the mutable fields of a task")
    public ResponseEntity<TaskResponse> replace(@PathVariable Long id,
                                                @Valid @RequestBody TaskRequest request,
                                                @AuthenticationPrincipal User currentUser) {
        TaskUpdateRequest update = new TaskUpdateRequest(
                request.title(),
                request.description(),
                request.status(),
                request.priority(),
                request.dueDate(),
                request.assigneeId(),
                Boolean.FALSE
        );
        return ResponseEntity.ok(taskService.update(id, update, currentUser));
    }

    @PatchMapping("/tasks/{id}")
    @Operation(summary = "Partially update a task (status, priority, assignee, ...)")
    public ResponseEntity<TaskResponse> patch(@PathVariable Long id,
                                              @Valid @RequestBody TaskUpdateRequest request,
                                              @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(taskService.update(id, request, currentUser));
    }

    @DeleteMapping("/tasks/{id}")
    @Operation(summary = "Delete a task (project owner or assignee)")
    public ResponseEntity<Void> delete(@PathVariable Long id,
                                       @AuthenticationPrincipal User currentUser) {
        taskService.delete(id, currentUser);
        return ResponseEntity.noContent().build();
    }
}
