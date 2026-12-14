package com.taskflow.task.dto;

import com.taskflow.task.TaskPriority;
import com.taskflow.task.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Partial update payload for PATCH /api/tasks/{id}.
 * Every field is optional; {@code null} means "leave unchanged".
 */
public record TaskUpdateRequest(

        @Schema(example = "Design the landing page")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,

        @Size(max = 2000, message = "description must be at most 2000 characters")
        String description,

        TaskStatus status,

        TaskPriority priority,

        LocalDate dueDate,

        Long assigneeId,

        @Schema(description = "Set to true to remove the current assignee")
        Boolean clearAssignee
) {
}
