package com.hms.notification;

import com.hms.common.ApiException;
import com.hms.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationRepository notificationRepository;
    private final NotificationLogRepository logRepository;
    private final ApplicationEventPublisher eventPublisher;

    @GetMapping
    public List<Notification> myNotifications() {
        return notificationRepository.findTop50ByRecipientUserIdOrderByCreatedAtDesc(SecurityUtils.currentUserId());
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount() {
        return Map.of("count", notificationRepository.countByRecipientUserIdAndReadFalse(SecurityUtils.currentUserId()));
    }

    @PatchMapping("/{id}/read")
    public Notification markRead(@PathVariable String id) {
        Notification n = notificationRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Notification not found."));
        if (!n.getRecipientUserId().equals(SecurityUtils.currentUserId())) {
            throw ApiException.forbidden("Cannot modify another user's notification.");
        }
        n.setRead(true);
        return notificationRepository.save(n);
    }

    @PatchMapping("/read-all")
    public Map<String, String> markAllRead() {
        String userId = SecurityUtils.currentUserId();
        var list = notificationRepository.findTop50ByRecipientUserIdOrderByCreatedAtDesc(userId);
        list.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(list);
        return Map.of("message", "All notifications marked as read.");
    }

    @GetMapping("/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public List<NotificationLog> logs() {
        return logRepository.findTop100ByOrderByCreatedAtDesc();
    }

    @PostMapping("/send-test")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> sendManual(@Valid @RequestBody ManualNotificationRequest req) {
        eventPublisher.publishEvent(new NotificationEvent(
                req.recipientUserId(), req.email(), req.phone(),
                req.category() != null ? req.category() : "HEALTH",
                req.title(), req.message()
        ));
        return Map.of("message", "Notification queued for delivery.");
    }

    public record ManualNotificationRequest(
            String recipientUserId,
            String email,
            String phone,
            String category,
            @NotBlank String title,
            @NotBlank String message
    ) {}
}
