package com.hms.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, String> {
    List<ChatMessage> findByConversationIdOrderBySentAtAsc(String conversationId);

    @Query("""
            SELECT COUNT(m) FROM ChatMessage m
            WHERE m.conversation.id = :convId
              AND m.sender.id <> :userId
              AND m.read = false
            """)
    long countUnread(@Param("convId") String convId, @Param("userId") String userId);

    @Modifying
    @Query("""
            UPDATE ChatMessage m SET m.read = true
            WHERE m.conversation.id = :convId
              AND m.sender.id <> :userId
              AND m.read = false
            """)
    void markRead(@Param("convId") String convId, @Param("userId") String userId);
}
