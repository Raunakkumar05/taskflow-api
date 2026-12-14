package com.taskflow.project;

import com.taskflow.auth.dto.UserResponse;
import com.taskflow.common.PageResponse;
import com.taskflow.common.Paging;
import com.taskflow.project.dto.ProjectRequest;
import com.taskflow.project.dto.ProjectResponse;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
@Tag(name = "Projects", description = "Create and manage projects and their members")
@SecurityRequirement(name = "bearerAuth")
public class ProjectController {

    private final ProjectService projectService;

    @PostMapping
    @Operation(summary = "Create a project (the authenticated user becomes the owner)")
    public ResponseEntity<ProjectResponse> create(@Valid @RequestBody ProjectRequest request,
                                                  @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.create(request, currentUser));
    }

    @GetMapping
    @Operation(summary = "List projects you own or belong to, with optional search and pagination")
    public ResponseEntity<PageResponse<ProjectResponse>> list(
            @RequestParam(required = false) String search,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal User currentUser) {
        Paging.validate(pageable, List.of("createdAt", "updatedAt", "name"));
        return ResponseEntity.ok(projectService.list(search, pageable, currentUser));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single project")
    public ResponseEntity<ProjectResponse> get(@PathVariable Long id,
                                               @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(projectService.get(id, currentUser));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a project (owner or admin only)")
    public ResponseEntity<ProjectResponse> update(@PathVariable Long id,
                                                  @Valid @RequestBody ProjectRequest request,
                                                  @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(projectService.update(id, request, currentUser));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a project and all of its tasks (owner or admin only)")
    public ResponseEntity<Void> delete(@PathVariable Long id,
                                       @AuthenticationPrincipal User currentUser) {
        projectService.delete(id, currentUser);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/members/{userId}")
    @Operation(summary = "Add a member to the project")
    public ResponseEntity<ProjectResponse> addMember(@PathVariable Long id,
                                                     @PathVariable Long userId,
                                                     @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(projectService.addMember(id, userId, currentUser));
    }

    @DeleteMapping("/{id}/members/{userId}")
    @Operation(summary = "Remove a member from the project")
    public ResponseEntity<ProjectResponse> removeMember(@PathVariable Long id,
                                                        @PathVariable Long userId,
                                                        @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(projectService.removeMember(id, userId, currentUser));
    }

    @GetMapping("/{id}/members")
    @Operation(summary = "List the members of a project")
    public ResponseEntity<List<UserResponse>> members(@PathVariable Long id,
                                                      @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(projectService.listMembers(id, currentUser));
    }
}
