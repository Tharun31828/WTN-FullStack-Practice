package com.hms.notification;

import com.hms.common.HmsProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {
    private final NotificationRepository notificationRepository;
    private final NotificationLogRepository logRepository;
    private final HmsProperties properties;
    private final SimpMessagingTemplate messagingTemplate;

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Async
    @EventListener
    public void onNotificationEvent(NotificationEvent event) {
        try {
            // 1. Persist in-app notification & push live over WebSocket if connected
            if (StringUtils.hasText(event.recipientUserId())) {
                Notification saved = notificationRepository.save(Notification.builder()
                        .recipientUserId(event.recipientUserId())
                        .category(event.category())
                        .title(event.title())
                        .message(event.message())
                        .build());
                messagingTemplate.convertAndSend("/topic/notifications/" + event.recipientUserId(), Map.of(
                        "id", saved.getId(),
                        "category", saved.getCategory(),
                        "title", saved.getTitle(),
                        "message", saved.getMessage(),
                        "read", false,
                        "createdAt", saved.getCreatedAt().toString()
                ));
            }

            // 2. Email delivery (real SMTP if enabled & configured, else safely logged in DB outbox)
            if (StringUtils.hasText(event.recipientEmail())) {
                deliverEmail(event);
            }

            // 3. SMS delivery (Twilio REST if enabled & configured, else safely logged in DB outbox)
            if (StringUtils.hasText(event.recipientPhone())) {
                deliverSms(event);
            }
        } catch (Exception ex) {
            log.warn("Notification dispatch error: {}", ex.getMessage());
        }
    }

    private void deliverEmail(NotificationEvent event) {
        NotificationLog entry = NotificationLog.builder()
                .recipientUserId(event.recipientUserId())
                .recipientAddress(event.recipientEmail())
                .channel("EMAIL")
                .category(event.category())
                .subject(event.title())
                .body(event.message())
                .attemptCount(1)
                .build();

        if (properties.notifications().emailEnabled() && mailSender != null) {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(properties.notifications().fromEmail());
                msg.setTo(event.recipientEmail());
                msg.setSubject("[HMS] " + event.title());
                msg.setText(event.message());
                mailSender.send(msg);
                entry.setStatus("SENT");
                entry.setSentAt(Instant.now());
            } catch (Exception ex) {
                entry.setStatus("FAILED");
                entry.setLastError(truncate(ex.getMessage(), 480));
                log.warn("SMTP email send failed to {}: {}", event.recipientEmail(), ex.getMessage());
            }
        } else {
            entry.setStatus("LOGGED");
            entry.setSentAt(Instant.now());
            log.info("[EMAIL-DEV] To={} | Subject={} | {}", event.recipientEmail(), event.title(), event.message());
        }
        logRepository.save(entry);
    }

    private void deliverSms(NotificationEvent event) {
        NotificationLog entry = NotificationLog.builder()
                .recipientUserId(event.recipientUserId())
                .recipientAddress(event.recipientPhone())
                .channel("SMS")
                .category(event.category())
                .subject(event.title())
                .body(event.message())
                .attemptCount(1)
                .build();

        var cfg = properties.notifications();
        if (cfg.smsEnabled() && StringUtils.hasText(cfg.twilioAccountSid()) && StringUtils.hasText(cfg.twilioAuthToken())) {
            try {
                String auth = Base64.getEncoder().encodeToString(
                        (cfg.twilioAccountSid() + ":" + cfg.twilioAuthToken()).getBytes(StandardCharsets.UTF_8));
                MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
                form.add("From", cfg.twilioFromNumber());
                form.add("To", event.recipientPhone());
                form.add("Body", event.title() + ": " + event.message());

                RestClient.create().post()
                        .uri("https://api.twilio.com/2010-04-01/Accounts/" + cfg.twilioAccountSid() + "/Messages.json")
                        .header("Authorization", "Basic " + auth)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve()
                        .toBodilessEntity();
                entry.setStatus("SENT");
                entry.setSentAt(Instant.now());
            } catch (Exception ex) {
                entry.setStatus("FAILED");
                entry.setLastError(truncate(ex.getMessage(), 480));
                log.warn("SMS send failed to {}: {}", event.recipientPhone(), ex.getMessage());
            }
        } else {
            entry.setStatus("LOGGED");
            entry.setSentAt(Instant.now());
            log.info("[SMS-DEV] To={} | {} - {}", event.recipientPhone(), event.title(), event.message());
        }
        logRepository.save(entry);
    }

    @Scheduled(fixedDelay = 300_000)
    public void retryFailedNotifications() {
        List<NotificationLog> failed = logRepository.findByStatusAndAttemptCountLessThan("FAILED", 3);
        for (NotificationLog entry : failed) {
            entry.setAttemptCount(entry.getAttemptCount() + 1);
            if ("EMAIL".equals(entry.getChannel()) && properties.notifications().emailEnabled() && mailSender != null) {
                try {
                    SimpleMailMessage msg = new SimpleMailMessage();
                    msg.setFrom(properties.notifications().fromEmail());
                    msg.setTo(entry.getRecipientAddress());
                    msg.setSubject("[HMS] " + entry.getSubject());
                    msg.setText(entry.getBody());
                    mailSender.send(msg);
                    entry.setStatus("SENT");
                    entry.setSentAt(Instant.now());
                    entry.setLastError(null);
                } catch (Exception ex) {
                    entry.setLastError(truncate(ex.getMessage(), 480));
                }
                logRepository.save(entry);
            }
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }
}
