package com.procurex.notification.controller;

import com.procurex.identity.domain.User;
import com.procurex.notification.dto.NotificationDtos.*;
import com.procurex.notification.service.NotificationService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<Page<NotificationResponse>> getNotifications(
            @AuthenticationPrincipal User currentUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(notificationService.getNotificationsForUser(currentUser, page, size));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCountResponse> getUnreadCount(
            @AuthenticationPrincipal User currentUser
    ) {
        return ResponseEntity.ok(notificationService.getUnreadCount(currentUser));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<NotificationResponse> markAsRead(
            @PathVariable UUID id,
            @AuthenticationPrincipal User currentUser
    ) {
        return ResponseEntity.ok(notificationService.markAsRead(id, currentUser));
    }

    @PostMapping("/mark-all-read")
    public ResponseEntity<Map<String, Integer>> markAllAsRead(
            @AuthenticationPrincipal User currentUser
    ) {
        int count = notificationService.markAllAsRead(currentUser);
        return ResponseEntity.ok(Map.of("markedReadCount", count));
    }

    @PostMapping("/outbox/process")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<OutboxProcessResult> processOutbox(
            @RequestParam(defaultValue = "50") int batchSize
    ) {
        return ResponseEntity.ok(notificationService.processOutbox(batchSize));
    }
}
