package com.taskflow.task.dto;

import com.taskflow.task.TaskPriority;
import com.taskflow.task.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record TaskRequest(

        @Schema(example = "Design the landing page")
        @NotBlank(message = "title is required")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,

        @Schema(example = "Hero section, feature grid and footer")
        @Size(max = 2000, message = "description must be at most 2000 characters")
        String description,

        @Schema(example = "TODO")
        TaskStatus status,

        @Schema(example = "HIGH")
        TaskPriority priority,

        @Schema(example = "2026-01-31")
        LocalDate dueDate,

        @Schema(example = "2", description = "ID of the project member the task is assigned to")
        Long assigneeId
) {
}
