package com.hms.notification;

import com.hms.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "chat_conversations", indexes = {
        @Index(name = "idx_chat_conv_p", columnList = "participant_a_id, participant_b_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatConversation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "participant_a_id", nullable = false)
    private User participantA;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "participant_b_id", nullable = false)
    private User participantB;

    @Column(length = 150)
    private String subject;

    @Column(name = "last_message_preview", length = 200)
    private String lastMessagePreview;

    @Column(name = "last_message_at")
    private Instant lastMessageAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = now;
        if (lastMessageAt == null) lastMessageAt = now;
    }

    public boolean includesUser(String userId) {
        return participantA.getId().equals(userId) || participantB.getId().equals(userId);
    }
}
