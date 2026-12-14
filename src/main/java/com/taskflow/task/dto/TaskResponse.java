package com.taskflow.task.dto;

import com.taskflow.auth.dto.UserResponse;
import com.taskflow.task.Task;
import com.taskflow.task.TaskPriority;
import com.taskflow.task.TaskStatus;

import java.time.Instant;
import java.time.LocalDate;

public record TaskResponse(
        Long id,
        String title,
        String description,
        TaskStatus status,
        TaskPriority priority,
        LocalDate dueDate,
        boolean overdue,
        Long projectId,
        String projectName,
        UserResponse assignee,
        Instant createdAt,
        Instant updatedAt
) {

    public static TaskResponse from(Task task) {
        boolean overdue = task.getDueDate() != null
                && task.getDueDate().isBefore(LocalDate.now())
                && task.getStatus() != TaskStatus.DONE;

        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus(),
                task.getPriority(),
                task.getDueDate(),
                overdue,
                task.getProject().getId(),
                task.getProject().getName(),
                task.getAssignee() == null ? null : UserResponse.from(task.getAssignee()),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }
}
