package com.stacklab.projecthub.dto.task;

import com.stacklab.projecthub.domain.entity.Task;
import com.stacklab.projecthub.domain.enums.TaskPriority;
import com.stacklab.projecthub.domain.enums.TaskStatus;

import java.time.Instant;

public record TaskResponse(
        Long id,
        String title,
        String description,
        Long projectId,
        String projectName,
        boolean projectArchived,
        Long projectManagerId,
        Long assigneeId,
        String assigneeName,
        String assigneeEmail,
        Instant deadline,
        TaskPriority priority,
        TaskStatus status,
        boolean overdue,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt
) {
    public static TaskResponse from(Task task, Instant now) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getProject().getId(),
                task.getProject().getName(),
                task.getProject().isArchived(),
                task.getProject().getManager().getId(),
                task.getAssignee().getId(),
                task.getAssignee().getFullName(),
                task.getAssignee().getEmail(),
                task.getDeadline(),
                task.getPriority(),
                task.getStatus(),
                task.isOverdue(now),
                task.getVersion(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getCompletedAt()
        );
    }
}
