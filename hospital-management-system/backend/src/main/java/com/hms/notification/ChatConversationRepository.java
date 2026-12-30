package com.hms.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ChatConversationRepository extends JpaRepository<ChatConversation, String> {
    @Query("""
            SELECT c FROM ChatConversation c
            WHERE c.participantA.id = :userId OR c.participantB.id = :userId
            ORDER BY c.lastMessageAt DESC
            """)
    List<ChatConversation> findByParticipant(@Param("userId") String userId);

    @Query("""
            SELECT c FROM ChatConversation c
            WHERE (c.participantA.id = :u1 AND c.participantB.id = :u2)
               OR (c.participantA.id = :u2 AND c.participantB.id = :u1)
            """)
    Optional<ChatConversation> findBetween(@Param("u1") String u1, @Param("u2") String u2);
}
