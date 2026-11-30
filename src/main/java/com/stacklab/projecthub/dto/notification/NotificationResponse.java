package com.stacklab.projecthub.dto.notification;

import com.stacklab.projecthub.domain.entity.Notification;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        Long recipientId,
        Long taskId,
        String title,
        String message,
        boolean read,
        Instant createdAt,
        Instant readAt
) {
    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getRecipient().getId(),
                notification.getTaskId(),
                notification.getTitle(),
                notification.getMessage(),
                notification.isRead(),
                notification.getCreatedAt(),
                notification.getReadAt()
        );
    }
}
