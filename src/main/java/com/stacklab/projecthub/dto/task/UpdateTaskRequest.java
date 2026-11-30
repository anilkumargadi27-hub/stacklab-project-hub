package com.stacklab.projecthub.dto.task;

import com.stacklab.projecthub.domain.enums.TaskPriority;
import com.stacklab.projecthub.domain.enums.TaskStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record UpdateTaskRequest(
        @NotNull(message = "Task version is required for optimistic locking")
        @Min(value = 1, message = "Task version must be at least 1")
        Long version,

        @Size(min = 2, max = 200, message = "Task title must be between 2 and 200 characters")
        String title,

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        String description,

        Long projectId,

        Long assigneeId,

        Instant deadline,

        TaskPriority priority,

        TaskStatus status
) {
}
