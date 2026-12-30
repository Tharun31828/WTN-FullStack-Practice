package com.hms.notification;

import com.hms.common.ApiException;
import com.hms.security.SecurityUtils;
import com.hms.security.UserPrincipal;
import com.hms.user.User;
import com.hms.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatService {
    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public List<ConversationDto> listMyConversations() {
        String userId = SecurityUtils.currentUserId();
        return conversationRepository.findByParticipant(userId).stream()
                .map(c -> toConvDto(c, userId))
                .toList();
    }

    @Transactional
    public ConversationDto startOrGetConversation(String targetUserId, String subject) {
        String meId = SecurityUtils.currentUserId();
        if (meId.equals(targetUserId)) {
            throw ApiException.badRequest("Cannot start a conversation with yourself.");
        }
        var existing = conversationRepository.findBetween(meId, targetUserId);
        if (existing.isPresent()) {
            return toConvDto(existing.get(), meId);
        }
        User me = userRepository.findByIdAndDeletedAtIsNull(meId)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        User target = userRepository.findByIdAndDeletedAtIsNull(targetUserId)
                .orElseThrow(() -> ApiException.notFound("Recipient user not found."));
        ChatConversation conv = conversationRepository.save(ChatConversation.builder()
                .participantA(me)
                .participantB(target)
                .subject(StringUtils.hasText(subject) ? subject.trim() : "Care Consultation")
                .lastMessageAt(Instant.now())
                .build());
        return toConvDto(conv, meId);
    }

    @Transactional
    public List<MessageDto> getMessages(String conversationId) {
        String userId = SecurityUtils.currentUserId();
        ChatConversation conv = findAndAuthorize(conversationId, userId);
        messageRepository.markRead(conv.getId(), userId);
        return messageRepository.findByConversationIdOrderBySentAtAsc(conv.getId()).stream()
                .map(this::toMsgDto)
                .toList();
    }

    @Transactional
    public MessageDto sendMessage(String conversationId, String body, UserPrincipal senderPrincipal) {
        String text = body == null ? "" : body.trim();
        if (text.isEmpty()) {
            throw ApiException.badRequest("Message cannot be empty.");
        }
        ChatConversation conv = findAndAuthorize(conversationId, senderPrincipal.getId());
        User sender = userRepository.findByIdAndDeletedAtIsNull(senderPrincipal.getId())
                .orElseThrow(() -> ApiException.notFound("Sender not found."));
        ChatMessage saved = messageRepository.save(ChatMessage.builder()
                .conversation(conv)
                .sender(sender)
                .body(text)
                .read(false)
                .build());
        conv.setLastMessagePreview(text.length() > 120 ? text.substring(0, 120) + "…" : text);
        conv.setLastMessageAt(saved.getSentAt());
        conversationRepository.save(conv);

        MessageDto dto = toMsgDto(saved);
        messagingTemplate.convertAndSend("/topic/chat/" + conv.getId(), dto);

        // Notify the other participant in real time
        User recipient = conv.getParticipantA().getId().equals(sender.getId())
                ? conv.getParticipantB() : conv.getParticipantA();
        eventPublisher.publishEvent(new NotificationEvent(
                recipient.getId(), null, null, "CHAT",
                "New message from " + sender.getFullName(),
                conv.getLastMessagePreview()
        ));
        return dto;
    }

    private ChatConversation findAndAuthorize(String conversationId, String userId) {
        ChatConversation conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> ApiException.notFound("Conversation not found."));
        if (!conv.includesUser(userId)) {
            throw ApiException.forbidden("You are not a participant of this conversation.");
        }
        return conv;
    }

    private ConversationDto toConvDto(ChatConversation c, String meId) {
        User other = c.getParticipantA().getId().equals(meId) ? c.getParticipantB() : c.getParticipantA();
        long unread = messageRepository.countUnread(c.getId(), meId);
        return new ConversationDto(c.getId(), other.getId(), other.getFullName(), other.getEmail(),
                c.getSubject(), c.getLastMessagePreview(), c.getLastMessageAt(), unread);
    }

    private MessageDto toMsgDto(ChatMessage m) {
        return new MessageDto(m.getId(), m.getConversation().getId(), m.getSender().getId(),
                m.getSender().getFullName(), m.getBody(), m.isRead(), m.getSentAt());
    }

    public record ConversationDto(String id, String otherUserId, String otherUserName, String otherUserEmail,
                                  String subject, String lastMessagePreview, Instant lastMessageAt, long unreadCount) {}
    public record MessageDto(String id, String conversationId, String senderId, String senderName,
                             String body, boolean read, Instant sentAt) {}
}
