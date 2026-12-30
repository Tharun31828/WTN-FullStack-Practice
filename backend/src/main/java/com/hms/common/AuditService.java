package com.hms.common;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditService {
    private final AuditLogRepository auditLogRepository;

    public void record(String action, String entityType, String entityId, String details) {
        String actorId = null;
        String actorEmail = "system";
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof com.hms.security.UserPrincipal p) {
            actorId = p.getId();
            actorEmail = p.getEmail();
        }
        saveAsync(actorId, actorEmail, action, entityType, entityId, details);
    }

    public void recordWithActor(String actorId, String actorEmail, String action, String entityType, String entityId, String details) {
        saveAsync(actorId, actorEmail, action, entityType, entityId, details);
    }

    @Async
    protected void saveAsync(String actorId, String actorEmail, String action, String entityType, String entityId, String details) {
        try {
            String safeDetails = details != null && details.length() > 990 ? details.substring(0, 990) : details;
            auditLogRepository.save(AuditLog.builder()
                    .actorUserId(actorId)
                    .actorEmail(actorEmail)
                    .action(action)
                    .entityType(entityType)
                    .entityId(entityId)
                    .details(safeDetails)
                    .build());
        } catch (Exception ex) {
            log.warn("Failed to write audit log: {}", ex.getMessage());
        }
    }
}
