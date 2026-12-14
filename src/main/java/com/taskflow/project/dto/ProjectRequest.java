package com.taskflow.project.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProjectRequest(

        @Schema(example = "Website Redesign")
        @NotBlank(message = "name is required")
        @Size(max = 120, message = "name must be at most 120 characters")
        String name,

        @Schema(example = "Revamp of the marketing site")
        @Size(max = 1000, message = "description must be at most 1000 characters")
        String description
) {
}
