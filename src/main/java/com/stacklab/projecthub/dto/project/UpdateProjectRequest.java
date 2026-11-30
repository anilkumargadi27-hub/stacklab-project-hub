package com.stacklab.projecthub.dto.project;

import jakarta.validation.constraints.Size;

public record UpdateProjectRequest(
        @Size(min = 2, max = 160, message = "Project name must be between 2 and 160 characters")
        String name,

        @Size(max = 4000, message = "Description must not exceed 4000 characters")
        String description,

        Long managerId,

        Boolean archived
) {
}
