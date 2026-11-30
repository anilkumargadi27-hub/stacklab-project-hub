package com.stacklab.projecthub.controller;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.dto.notification.NotificationInboxResponse;
import com.stacklab.projecthub.dto.notification.NotificationResponse;
import com.stacklab.projecthub.security.CurrentUserService;
import com.stacklab.projecthub.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "In-app notification inbox scoped strictly to the current user")
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUserService currentUserService;

    public NotificationController(
            NotificationService notificationService,
            CurrentUserService currentUserService) {
        this.notificationService = notificationService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Operation(summary = "List the authenticated user's notifications and unread count")
    public ResponseEntity<NotificationInboxResponse> listNotifications(
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(
                notificationService.getInbox(caller, unreadOnly, page, size, sortBy, sortDir));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark one of the user's own notifications as read")
    public ResponseEntity<NotificationResponse> markRead(@PathVariable Long id) {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(notificationService.markAsRead(caller, id));
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark all unread notifications for the authenticated user as read")
    public ResponseEntity<Map<String, Integer>> markAllRead() {
        User caller = currentUserService.requireActiveUser();
        int updated = notificationService.markAllAsRead(caller);
        return ResponseEntity.ok(Map.of("markedReadCount", updated));
    }
}
