package com.stacklab.projecthub.dto.activity;

import com.stacklab.projecthub.domain.entity.ActivityLog;
import com.stacklab.projecthub.domain.enums.ActivityAction;
import com.stacklab.projecthub.domain.enums.ActivityEntityType;

import java.time.Instant;

public record ActivityLogResponse(
        Long id,
        Long actorId,
        String actorName,
        String actorEmail,
        Long projectId,
        Long taskId,
        ActivityEntityType entityType,
        Long entityId,
        ActivityAction action,
        String summary,
        String details,
        Instant createdAt
) {
    public static ActivityLogResponse from(ActivityLog log) {
        return new ActivityLogResponse(
                log.getId(),
                log.getActor().getId(),
                log.getActor().getFullName(),
                log.getActor().getEmail(),
                log.getProjectId(),
                log.getTaskId(),
                log.getEntityType(),
                log.getEntityId(),
                log.getAction(),
                log.getSummary(),
                log.getDetails(),
                log.getCreatedAt()
        );
    }
}
