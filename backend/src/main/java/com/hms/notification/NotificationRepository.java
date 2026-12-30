package com.hms.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, String> {
    List<Notification> findTop50ByRecipientUserIdOrderByCreatedAtDesc(String userId);
    long countByRecipientUserIdAndReadFalse(String userId);
}
