package com.taskflow.admin;

import com.taskflow.auth.dto.UserResponse;
import com.taskflow.common.PageResponse;
import com.taskflow.common.Paging;
import com.taskflow.common.exception.ConflictException;
import com.taskflow.common.exception.ResourceNotFoundException;
import com.taskflow.user.Role;
import com.taskflow.user.User;
import com.taskflow.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
/**
 * Admin-only endpoints, protected both by the URL rule in SecurityConfig
 * and by {@code @PreAuthorize} (defence in depth).
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "User administration (ADMIN role only)")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final UserRepository userRepository;

    @GetMapping
    @Operation(summary = "List all registered users")
    public ResponseEntity<PageResponse<UserResponse>> list(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Paging.validate(pageable, List.of("createdAt", "fullName", "email", "role"));
        return ResponseEntity.ok(PageResponse.from(userRepository.findAll(pageable), UserResponse::from));
    }

    @PatchMapping("/{id}/role")
    @Operation(summary = "Promote or demote a user")
    public ResponseEntity<UserResponse> changeRole(@PathVariable Long id,
                                                   @RequestParam Role role,
                                                   @AuthenticationPrincipal User currentUser) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));

        if (user.getId().equals(currentUser.getId())) {
            throw new ConflictException("You cannot change your own role");
        }

        user.setRole(role);
        return ResponseEntity.ok(UserResponse.from(userRepository.save(user)));
    }
}
