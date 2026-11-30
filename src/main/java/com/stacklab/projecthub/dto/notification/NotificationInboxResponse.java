package com.stacklab.projecthub.dto.notification;

import com.stacklab.projecthub.dto.common.PagedResponse;

public record NotificationInboxResponse(
        long unreadCount,
        PagedResponse<NotificationResponse> notifications
) {
}
