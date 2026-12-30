package com.hms.notification;

/**
 * Lightweight Spring ApplicationEvent replacing Kafka for a 100-150 user single-node HMS deployment.
 */
public record NotificationEvent(
        String recipientUserId,
        String recipientEmail,
        String recipientPhone,
        String category,
        String title,
        String message
) {}
