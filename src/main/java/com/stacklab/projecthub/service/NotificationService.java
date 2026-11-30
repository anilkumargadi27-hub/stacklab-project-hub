package com.stacklab.projecthub.service;

import com.stacklab.projecthub.domain.entity.Notification;
import com.stacklab.projecthub.domain.entity.Task;
import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.dto.notification.NotificationInboxResponse;
import com.stacklab.projecthub.dto.notification.NotificationResponse;
import com.stacklab.projecthub.exception.ApiException;
import com.stacklab.projecthub.repository.NotificationRepository;
import com.stacklab.projecthub.repository.PaginationUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

@Service
public class NotificationService {

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "createdAt", "createdAt",
            "id", "id",
            "read", "read"
    );

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    @Transactional
    public void notifyTaskAssigned(User recipient, Task task, User actor, boolean reassignment, Instant now) {
        String title = reassignment ? "Task reassigned to you" : "New task assigned";
        String message = String.format(
                "%s assigned you task #%d '%s' in project '%s' (priority: %s).",
                actor.getFullName(),
                task.getId(),
                task.getTitle(),
                task.getProject().getName(),
                task.getPriority().getLabel()
        );
        Notification notification = new Notification(recipient, task.getId(), title, message, now);
        notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public NotificationInboxResponse getInbox(
            User caller,
            Boolean unreadOnly,
            int page,
            int size,
            String sortBy,
            String sortDir) {

        String resolvedSortBy = (sortBy == null || sortBy.isBlank()) ? "createdAt" : sortBy.trim();
        String resolvedSortDir = (sortDir == null || sortDir.isBlank()) ? "desc" : sortDir.trim().toLowerCase();
        Pageable pageable = PaginationUtils.buildPageable(
                page, size, resolvedSortBy, resolvedSortDir, "createdAt", SORT_FIELDS);

        Page<Notification> pageResult = Boolean.TRUE.equals(unreadOnly)
                ? notificationRepository.findByRecipientIdAndRead(caller.getId(), false, pageable)
                : notificationRepository.findByRecipientId(caller.getId(), pageable);

        long unreadCount = notificationRepository.countByRecipientIdAndReadFalse(caller.getId());
        PagedResponse<NotificationResponse> paged = PaginationUtils.toPagedResponse(
                pageResult.map(NotificationResponse::from), resolvedSortBy, resolvedSortDir);

        return new NotificationInboxResponse(unreadCount, paged);
    }

    @Transactional
    public NotificationResponse markAsRead(User caller, Long notificationId) {
        Notification notification = notificationRepository.findWithRecipientById(notificationId)
                .orElseThrow(() -> ApiException.notFound("Notification with id " + notificationId + " was not found"));

        if (!notification.getRecipient().getId().equals(caller.getId())) {
            throw ApiException.forbidden("ACCESS_DENIED",
                    "You can only mark your own notifications as read");
        }

        notification.markRead(clock.instant());
        return NotificationResponse.from(notificationRepository.save(notification));
    }

    @Transactional
    public int markAllAsRead(User caller) {
        return notificationRepository.markAllReadByRecipientId(caller.getId(), clock.instant());
    }
}
