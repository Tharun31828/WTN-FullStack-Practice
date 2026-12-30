package com.hms.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, String> {
    List<NotificationLog> findTop100ByOrderByCreatedAtDesc();
    List<NotificationLog> findByStatusAndAttemptCountLessThan(String status, int maxAttempts);
}
