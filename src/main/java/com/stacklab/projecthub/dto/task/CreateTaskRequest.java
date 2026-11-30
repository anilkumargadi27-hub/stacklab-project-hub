package com.stacklab.projecthub.dto.task;

import com.stacklab.projecthub.domain.enums.TaskPriority;
import com.stacklab.projecthub.domain.enums.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CreateTaskRequest(
        @NotBlank(message = "Task title is required")
        @Size(min = 2, max = 200, message = "Task title must be between 2 and 200 characters")
        String title,

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        String description,

        @NotNull(message = "Project ID is required")
        Long projectId,

        @NotNull(message = "Assignee ID is required")
        Long assigneeId,

        @NotNull(message = "Deadline timestamp (UTC/ISO-8601) is required")
        Instant deadline,

        @NotNull(message = "Priority is required")
        TaskPriority priority,

        TaskStatus status
) {
}
