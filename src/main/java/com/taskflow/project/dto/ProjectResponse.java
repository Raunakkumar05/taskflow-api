package com.taskflow.project.dto;

import com.taskflow.auth.dto.UserResponse;
import com.taskflow.project.Project;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

public record ProjectResponse(
        Long id,
        String name,
        String description,
        UserResponse owner,
        List<UserResponse> members,
        int taskCount,
        Instant createdAt,
        Instant updatedAt
) {

    public static ProjectResponse from(Project project) {
        List<UserResponse> members = project.getMembers().stream()
                .sorted(Comparator.comparing(member -> member.getFullName().toLowerCase()))
                .map(UserResponse::from)
                .toList();

        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                UserResponse.from(project.getOwner()),
                members,
                project.getTasks().size(),
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }
}
