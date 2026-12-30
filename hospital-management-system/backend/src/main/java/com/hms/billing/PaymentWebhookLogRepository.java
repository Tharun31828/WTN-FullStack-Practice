package com.hms.billing;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentWebhookLogRepository extends JpaRepository<PaymentWebhookLog, String> {
    boolean existsByEventId(String eventId);
}
